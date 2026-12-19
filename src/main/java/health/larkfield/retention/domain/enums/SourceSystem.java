package health.larkfield.retention.domain.enums;

public enum SourceSystem {
    CAMPAIGNS,
    AI_ASSISTANT,
    COACH,
    CLINICAL_OPS,
    TRANSACTIONAL,
    RETENTION_ENGINE;

    /** Coach calls are excluded from the policy service's frequency window. */
    public boolean isAutomatedSender() {
        return this != COACH;
    }
}
