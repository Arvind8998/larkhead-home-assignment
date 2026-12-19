package health.larkfield.retention.domain.enums;

public enum PolicyDecision {
    ALLOW,
    BLOCK,
    /** The policy service could not be reached. We do not send on an unknown answer. */
    UNAVAILABLE
}
