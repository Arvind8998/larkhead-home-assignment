package health.larkfield.retention.domain.enums;

public enum MessageCategory {
    MARKETING,
    ENGAGEMENT,
    CLINICAL,
    TRANSACTIONAL;

    public String wireValue() {
        return name().toLowerCase();
    }
}
