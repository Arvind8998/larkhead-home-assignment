package health.larkfield.retention.domain.enums;

import java.util.Optional;

public enum Channel {
    EMAIL,
    SMS,
    PUSH,
    IN_APP,
    CALL;

    /** The contact-policy service only accepts the four automated channels. */
    public boolean isAutomated() {
        return this != CALL;
    }

    /** Wire value expected by the contact-policy service. */
    public String wireValue() {
        return name().toLowerCase();
    }

    public static Optional<Channel> fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalised = raw.trim().toUpperCase().replace('-', '_');
        for (Channel c : values()) {
            if (c.name().equals(normalised)) {
                return Optional.of(c);
            }
        }
        return Optional.empty();
    }
}
