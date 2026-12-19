package health.larkfield.retention.domain.enums;

public enum MemberStatus {
    ACTIVE,
    TERMINATED,
    DELETED;

    public boolean contactable() {
        return this == ACTIVE;
    }
}
