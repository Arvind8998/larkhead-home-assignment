package health.larkfield.retention.domain.enums;

public enum OutreachOutcome {
    /** Policy allowed it and we handed it to the delivery layer. */
    SENT,
    /** Policy said no. The reason is recorded alongside. */
    BLOCKED_BY_POLICY,
    /** We decided not to ask: no consented channel, unknown timezone, our own cadence. */
    SUPPRESSED_BY_ENGINE,
    /** Held back deliberately so the effect of outreach can be measured. */
    HELD_OUT,
    /** Policy service unreachable after retries. Nothing was sent. */
    POLICY_UNAVAILABLE,
    /** Planned only; this was a dry run. */
    PLANNED
}
