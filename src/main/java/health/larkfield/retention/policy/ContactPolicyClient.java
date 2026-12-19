package health.larkfield.retention.policy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MessageCategory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The only route to the contact-policy service.
 *
 * <p>Three properties of that service shape this client, and the first two are stated in its
 * own documentation:
 *
 * <ol>
 *   <li><b>An allow counts as a send.</b> Asking is not free — the service records the
 *       message as gone out and the member's 24-hour frequency window closes behind it. So
 *       this client is never used to explore options. The caller decides on exactly one
 *       channel first and asks once. Trying email, then SMS, then push until one says yes
 *       would burn a member's daily allowance on messages that were never sent.</li>
 *   <li><b>It can fail.</b> Roughly one call in fifty returns a 503. Transport failures and
 *       5xx are retried with a short backoff, because the service states it did not process
 *       those. A 2xx answer is never retried, whichever way it went.</li>
 *   <li><b>It can be down altogether,</b> which is different from flaky and has to be
 *       handled differently. See the circuit breaker below.</li>
 * </ol>
 *
 * <h2>The circuit breaker</h2>
 *
 * <p>Retrying is right for a service that fails one call in fifty and wrong for one that is
 * not running. With the stub stopped, every member costs the full ladder — four attempts
 * plus backoff, about a second and a half — before being skipped. Over a thousand members
 * that is twenty minutes of a run achieving nothing, while hammering a dependency that is
 * already in trouble.
 *
 * <p>So after {@code circuitBreakerThreshold} consecutive failures the circuit opens and
 * every further call fails immediately without touching the network, until the cooldown
 * elapses and one request is allowed through to test the water. Any success closes it again.
 * Members skipped this way are still recorded as {@code POLICY_UNAVAILABLE}: nothing is sent
 * on an unknown answer, and the run reports honestly how many it could not clear.
 */
@Component
@Slf4j
public class ContactPolicyClient {

    private final RestClient restClient;
    private final LarkfieldProperties.Policy config;
    private final ObjectMapper objectMapper;

    private final AtomicLong checksMade = new AtomicLong();
    private final AtomicLong retriesMade = new AtomicLong();
    private final AtomicLong shortCircuited = new AtomicLong();
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final AtomicInteger consecutiveRejections = new AtomicInteger();
    private final AtomicReference<Instant> circuitOpenUntil = new AtomicReference<>();

    public ContactPolicyClient(@Qualifier("contactPolicyRestClient") RestClient restClient,
                               LarkfieldProperties properties,
                               ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.config = properties.getPolicy();
        this.objectMapper = objectMapper;
    }

    /**
     * Asks whether one specific message may be sent.
     *
     * @throws PolicyUnavailableException if the service never gave a usable answer, or the
     *                                    circuit is open because it is evidently down
     */
    public PolicyCheckResponse check(String memberId, Channel channel,
                                     MessageCategory category, Instant sendAt) {
        if (circuitIsOpen()) {
            shortCircuited.incrementAndGet();
            throw new PolicyUnavailableException(
                    PolicyUnavailableException.CIRCUIT_OPEN,
                    "Contact-policy service appears to be down; not calling it for " + memberId
                            + " until " + circuitOpenUntil.get());
        }

        PolicyCheckRequest request = PolicyCheckRequest.of(memberId, channel, category, sendAt);
        byte[] payload = serialise(request);
        RuntimeException lastFailure = null;

        for (int attempt = 0; attempt <= config.getMaxRetries(); attempt++) {
            if (attempt > 0) {
                retriesMade.incrementAndGet();
                sleepBeforeRetry(attempt);
            }
            try {
                checksMade.incrementAndGet();
                PolicyCheckResponse response = restClient.post()
                        .uri("/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(payload.length))
                        .body(payload)
                        .retrieve()
                        .body(PolicyCheckResponse.class);

                if (response == null || response.decision() == null) {
                    lastFailure = new PolicyUnavailableException(
                            PolicyUnavailableException.NO_RESPONSE,
                            "Contact-policy service returned an empty body for " + memberId);
                    continue;
                }
                recordSuccess();
                return response;

            } catch (RestClientException e) {
                // 4xx surfaces here too; retrying a bad request would only repeat it, and a
                // request we got wrong says nothing about the service's health.
                if (e instanceof HttpClientErrorException clientError) {
                    // The body is the whole diagnosis — it names the field it did not like.
                    // Swallowing it leaves "rejected the request" and nothing to act on.
                    int rejections = consecutiveRejections.incrementAndGet();
                    String detail = "%s rejected %s: HTTP %s %s | we sent: %s".formatted(
                            "Contact-policy service", memberId,
                            clientError.getStatusCode().value(),
                            clientError.getResponseBodyAsString(),
                            describe(request));
                    if (rejections == 1 || rejections % 500 == 0) {
                        log.error("{} (rejection {} of this run — the request shape or the "
                                + "endpoint is wrong, not the members)", detail, rejections);
                    }
                    if (rejections >= config.getCircuitBreakerThreshold()
                            && circuitOpenUntil.get() == null) {
                        circuitOpenUntil.set(Instant.now().plus(config.getCircuitBreakerCooldown()));
                        log.error("Contact-policy service rejected {} requests in a row. That is a "
                                + "contract or endpoint problem on our side, not a member problem, "
                                + "so the rest of this run is skipped rather than repeated.", rejections);
                    }
                    throw new PolicyUnavailableException(
                            PolicyUnavailableException.REQUEST_REJECTED, detail, e);
                }
                lastFailure = e;
                log.debug("Policy check attempt {} failed for {}: {}", attempt + 1, memberId, e.getMessage());
            }
        }

        recordFailure();
        throw new PolicyUnavailableException(
                PolicyUnavailableException.NO_RESPONSE,
                "Contact-policy service unavailable for %s after %d attempts"
                        .formatted(memberId, config.getMaxRetries() + 1), lastFailure);
    }

    public boolean isReachable() {
        try {
            restClient.get().uri("/health").retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    /** True while we are deliberately not calling the service. */
    public boolean circuitIsOpen() {
        Instant until = circuitOpenUntil.get();
        if (until == null) {
            return false;
        }
        if (Instant.now().isAfter(until)) {
            // Cooldown elapsed: let one request through to see whether it has recovered.
            circuitOpenUntil.compareAndSet(until, null);
            consecutiveFailures.set(config.getCircuitBreakerThreshold() - 1);
            return false;
        }
        return true;
    }

    /**
     * Serialises the body up front so {@code Content-Length} is always set.
     *
     * <p>The policy service is a Python {@code BaseHTTPRequestHandler} speaking HTTP/1.0, and
     * it reads a request body as {@code self.rfile.read(int(headers["Content-Length"], 0))}.
     * It has no chunked-encoding support whatsoever: with no Content-Length it reads zero
     * bytes, falls back to an empty object, and rejects the request as missing every required
     * field — a 400 for every member, identical, regardless of who the member is.
     *
     * <p>Handing the client a {@code byte[]} rather than an object to serialise makes the
     * length known before the request is opened, so it can never be streamed chunked. Not a
     * nicety: it is the difference between the service seeing our body and seeing nothing.
     */
    private byte[] serialise(PolicyCheckRequest request) {
        try {
            return objectMapper.writeValueAsBytes(request);
        } catch (JsonProcessingException e) {
            throw new PolicyUnavailableException(
                    PolicyUnavailableException.REQUEST_REJECTED,
                    "Could not serialise the policy request for " + request.memberId(), e);
        }
    }

    /**
     * The JSON actually put on the wire, serialised by the same mapper the request used.
     *
     * <p>Deliberately not a hand-written reconstruction of the fields. If the bug is that the
     * body is serialised under the wrong names, a reconstruction would print the shape we
     * intended and hide the very thing being diagnosed.
     */
    private String describe(PolicyCheckRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            return "<could not serialise request: " + e.getMessage() + ">";
        }
    }

    private void recordSuccess() {
        consecutiveFailures.set(0);
        consecutiveRejections.set(0);
        if (circuitOpenUntil.getAndSet(null) != null) {
            log.info("Contact-policy service is answering again; resuming checks");
        }
    }

    private void recordFailure() {
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= config.getCircuitBreakerThreshold() && circuitOpenUntil.get() == null) {
            Duration cooldown = config.getCircuitBreakerCooldown();
            circuitOpenUntil.set(Instant.now().plus(cooldown));
            log.warn("Contact-policy service failed {} times in a row; not calling it for {}s. "
                            + "Remaining members this run are recorded as POLICY_UNAVAILABLE and nothing is sent.",
                    failures, cooldown.toSeconds());
        }
    }

    public long checksMade() {
        return checksMade.get();
    }

    public long retriesMade() {
        return retriesMade.get();
    }

    /** Members skipped without a network call because the circuit was open. */
    public long shortCircuited() {
        return shortCircuited.get();
    }

    private void sleepBeforeRetry(int attempt) {
        long millis = config.getRetryBackoff().toMillis() * (1L << (attempt - 1));
        try {
            Thread.sleep(Math.min(millis, 2_000L));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PolicyUnavailableException(
                    PolicyUnavailableException.NO_RESPONSE,
                    "Interrupted while retrying the policy service", e);
        }
    }
}
