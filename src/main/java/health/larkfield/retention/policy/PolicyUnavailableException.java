package health.larkfield.retention.policy;

/**
 * The policy service could not be reached, or kept failing. Nothing is sent on an unknown
 * answer: a message we were not cleared to send is worse than a message delayed by a day.
 *
 * <p>Carries a short stable {@link #reason()} alongside the readable message. The message
 * names the member and, for the circuit breaker, the time the circuit reopens — useful in a
 * log, useless as a stored value, because every member would produce a different string and
 * the run summary would group a thousand failures into a thousand buckets of one. The reason
 * code is what gets persisted and counted; the message is what gets logged.
 */
public class PolicyUnavailableException extends RuntimeException {

    /** Retries exhausted: the service never gave a usable answer. */
    public static final String NO_RESPONSE = "no_response";
    /** We did not call: consecutive failures showed the service is down. */
    public static final String CIRCUIT_OPEN = "circuit_open";
    /** The service refused the request itself — our bug, not its health. */
    public static final String REQUEST_REJECTED = "request_rejected";

    private final String reason;

    public PolicyUnavailableException(String reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public PolicyUnavailableException(String reason, String message) {
        this(reason, message, null);
    }

    public String reason() {
        return reason;
    }
}
