package health.larkfield.retention.policy;

import com.fasterxml.jackson.databind.ObjectMapper;
import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.model.OutreachAttemptEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The policy service is owned by another team and has two awkward properties: an allow
 * counts as a send, and it fails about one call in fifty. These tests pin down how we behave
 * around both, because getting either wrong sends messages we were not cleared to send.
 */
class ContactPolicyClientTest {

    private static final Instant SEND_AT = Instant.parse("2026-11-30T14:30:00Z");

    private MockRestServiceServer server;
    private ContactPolicyClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://policy.test");
        server = MockRestServiceServer.bindTo(builder).build();

        LarkfieldProperties properties = new LarkfieldProperties();
        properties.getPolicy().setMaxRetries(3);
        properties.getPolicy().setRetryBackoff(Duration.ofMillis(1));
        client = new ContactPolicyClient(builder.build(), properties, new ObjectMapper());
    }

    @Test
    @DisplayName("Sends the other team's wire format, not ours")
    void usesTheContract() {
        server.expect(once(), requestTo("http://policy.test/check"))
                .andExpect(MockRestRequestMatchers.method(org.springframework.http.HttpMethod.POST))
                .andExpect(jsonPath("$.member_id").value("M00042"))
                .andExpect(jsonPath("$.channel").value("sms"))
                .andExpect(jsonPath("$.category").value("engagement"))
                .andExpect(jsonPath("$.send_at").value("2026-11-30T14:30:00Z"))
                .andRespond(withSuccess("{\"decision\":\"allow\"}", MediaType.APPLICATION_JSON));

        PolicyCheckResponse response =
                client.check("M00042", Channel.SMS, MessageCategory.ENGAGEMENT, SEND_AT);

        assertThat(response.allowed()).isTrue();
        server.verify();
    }

    @Test
    @DisplayName("Content-Length is always set, because the service cannot read a chunked body")
    void alwaysSendsContentLength() {
        // The policy service is a Python BaseHTTPRequestHandler on HTTP/1.0. It reads
        // exactly Content-Length bytes and has no chunked support: without that header it
        // reads nothing, sees an empty object, and 400s every member identically. This is a
        // regression test for a real outage, not a style preference.
        server.expect(once(), requestTo("http://policy.test/check"))
                .andExpect(MockRestRequestMatchers.header(HttpHeaders.CONTENT_TYPE,
                        MediaType.APPLICATION_JSON_VALUE))
                .andExpect(MockRestRequestMatchers.headerDoesNotExist("Transfer-Encoding"))
                .andExpect(request -> {
                    String length = request.getHeaders().getFirst(HttpHeaders.CONTENT_LENGTH);
                    assertThat(length)
                            .as("Content-Length must be set or the service reads an empty body")
                            .isNotNull();
                    assertThat(Integer.parseInt(length)).isPositive();
                })
                .andExpect(jsonPath("$.member_id").value("M00042"))
                .andRespond(withSuccess("{\"decision\":\"allow\"}", MediaType.APPLICATION_JSON));

        assertThat(client.check("M00042", Channel.PUSH, MessageCategory.ENGAGEMENT, SEND_AT)
                .allowed()).isTrue();
        server.verify();
    }

    @Test
    @DisplayName("A block is returned with its reason, never retried")
    void blockIsFinal() {
        server.expect(once(), requestTo("http://policy.test/check"))
                .andRespond(withSuccess(
                        "{\"decision\":\"block\",\"reason\":\"quiet_hours\"}",
                        MediaType.APPLICATION_JSON));

        PolicyCheckResponse response =
                client.check("M00042", Channel.PUSH, MessageCategory.ENGAGEMENT, SEND_AT);

        assertThat(response.allowed()).isFalse();
        assertThat(response.reason()).isEqualTo("quiet_hours");
        server.verify();
    }

    @Test
    @DisplayName("A 503 is retried, because the service states it did not process the request")
    void retriesServerErrors() {
        server.expect(times(2), requestTo("http://policy.test/check"))
                .andRespond(withServerError());
        server.expect(once(), requestTo("http://policy.test/check"))
                .andRespond(withSuccess("{\"decision\":\"allow\"}", MediaType.APPLICATION_JSON));

        assertThat(client.check("M00042", Channel.EMAIL, MessageCategory.ENGAGEMENT, SEND_AT)
                .allowed()).isTrue();
        assertThat(client.retriesMade()).isEqualTo(2);
        server.verify();
    }

    @Test
    @DisplayName("When the retries run out we raise rather than send on an unknown answer")
    void givesUpRatherThanGuessing() {
        server.expect(times(4), requestTo("http://policy.test/check"))
                .andRespond(withServerError());

        assertThatThrownBy(() ->
                client.check("M00042", Channel.EMAIL, MessageCategory.ENGAGEMENT, SEND_AT))
                .isInstanceOf(PolicyUnavailableException.class)
                .hasMessageContaining("M00042");

        server.verify();
    }

    @Test
    @DisplayName("A 4xx is our mistake, so repeating it is pointless")
    void doesNotRetryClientErrors() {
        server.expect(once(), requestTo("http://policy.test/check"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() ->
                client.check("M00042", Channel.EMAIL, MessageCategory.ENGAGEMENT, SEND_AT))
                .isInstanceOf(PolicyUnavailableException.class);

        server.verify();
    }

    @Test
    @DisplayName("Once the service is evidently down we stop calling it and fail fast")
    void circuitBreakerOpens() {
        LarkfieldProperties properties = new LarkfieldProperties();
        properties.getPolicy().setMaxRetries(0);
        properties.getPolicy().setRetryBackoff(Duration.ofMillis(1));
        properties.getPolicy().setCircuitBreakerThreshold(3);
        properties.getPolicy().setCircuitBreakerCooldown(Duration.ofMinutes(5));

        RestClient.Builder builder = RestClient.builder().baseUrl("http://policy.test");
        MockRestServiceServer downServer = MockRestServiceServer.bindTo(builder).build();
        ContactPolicyClient breakingClient = new ContactPolicyClient(builder.build(), properties, new ObjectMapper());

        // Exactly three calls reach the wire; after that the circuit is open.
        downServer.expect(times(3), requestTo("http://policy.test/check"))
                .andRespond(withServerError());

        for (int i = 0; i < 3; i++) {
            final int attempt = i;
            assertThatThrownBy(() -> breakingClient.check(
                    "M0000" + attempt, Channel.EMAIL, MessageCategory.ENGAGEMENT, SEND_AT))
                    .isInstanceOf(PolicyUnavailableException.class);
        }
        assertThat(breakingClient.circuitIsOpen()).isTrue();

        // Ten more members cost nothing: no HTTP, and nothing is sent on an unknown answer.
        for (int i = 0; i < 10; i++) {
            final int attempt = i;
            assertThatThrownBy(() -> breakingClient.check(
                    "M1000" + attempt, Channel.EMAIL, MessageCategory.ENGAGEMENT, SEND_AT))
                    .isInstanceOf(PolicyUnavailableException.class)
                    .hasMessageContaining("appears to be down");
        }

        assertThat(breakingClient.shortCircuited()).isEqualTo(10);
        downServer.verify();   // still only the first three requests
    }

    @Test
    @DisplayName("A success closes the circuit again")
    void circuitClosesOnSuccess() {
        server.expect(once(), requestTo("http://policy.test/check"))
                .andRespond(withSuccess("{\"decision\":\"allow\"}", MediaType.APPLICATION_JSON));

        client.check("M00042", Channel.PUSH, MessageCategory.ENGAGEMENT, SEND_AT);

        assertThat(client.circuitIsOpen()).isFalse();
        assertThat(client.shortCircuited()).isZero();
        server.verify();
    }

    @Test
    @DisplayName("Failures carry a short stable reason, so a run summary groups them")
    void failuresCarryAStableReasonCode() {
        server.expect(times(4), requestTo("http://policy.test/check"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.check("M00042", Channel.EMAIL, MessageCategory.ENGAGEMENT, SEND_AT))
                .isInstanceOf(PolicyUnavailableException.class)
                .extracting(e -> ((PolicyUnavailableException) e).reason())
                .isEqualTo(PolicyUnavailableException.NO_RESPONSE);

        server.verify();
    }

    @Test
    @DisplayName("Reason codes fit the column they are stored in, whatever the message says")
    void reasonCodesFitTheColumn() {
        // The readable message names the member and a timestamp and is deliberately long.
        // Only the code is persisted, and it has to fit: a diagnostic string overflowing its
        // column once aborted an entire run with a DataException.
        for (String reason : new String[]{
                PolicyUnavailableException.NO_RESPONSE,
                PolicyUnavailableException.CIRCUIT_OPEN,
                PolicyUnavailableException.REQUEST_REJECTED}) {
            assertThat(reason)
                    .isNotBlank()
                    .hasSizeLessThanOrEqualTo(OutreachAttemptEntity.POLICY_REASON_MAX)
                    .doesNotContain(" ");
        }
    }

    @Test
    @DisplayName("Calls are not an automated channel and never reach this service")
    void callsAreRejectedBeforeTheWire() {
        assertThatThrownBy(() ->
                client.check("M00042", Channel.CALL, MessageCategory.ENGAGEMENT, SEND_AT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("automated channels");

        server.verify();   // nothing was sent
    }
}
