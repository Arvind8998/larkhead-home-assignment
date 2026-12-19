package health.larkfield.retention.domain.enums;

public enum EventType {
    APP_OPEN,
    PUSH_OPENED,
    MEAL_LOGGED,
    WEIGHT_LOGGED,
    WATER_LOGGED,
    LESSON_COMPLETED,
    CHAT_MESSAGE_SENT;

    /** Logging something is a stronger signal of engagement than merely opening the app. */
    public boolean isTrackingAction() {
        return this == MEAL_LOGGED || this == WEIGHT_LOGGED || this == WATER_LOGGED;
    }
}
