package health.larkfield.retention.domain.enums;

/** The health program a member is enrolled in. */
public enum Program {
    WEIGHT,
    GLP1,
    GI;

    /**
     * GLP-1 members are on medication. A drop in logging can mean side effects rather than
     * lost motivation, so these members are routed to a human and never receive automated
     * weight or streak messaging.
     */
    public boolean requiresClinicalCare() {
        return this == GLP1;
    }
}
