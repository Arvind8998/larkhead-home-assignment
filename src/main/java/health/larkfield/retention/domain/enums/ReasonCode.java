package health.larkfield.retention.domain.enums;

/**
 * Why a member is on the morning list. Every row shows exactly one primary reason, because a
 * list that gives a coach four explanations gives them none.
 */
public enum ReasonCode {
    NEVER_ACTIVATED("Enrolled but has never used the app"),
    SILENT_IN_FRAGILE_WEEK("Went quiet during the first week, when most members drop out"),
    WINDOW_CLOSING("Silent long enough that the chance of coming back unaided is falling fast"),
    AWAITING_COACH_REPLY("Messaged their coach and has not had a reply"),
    AUTOMATION_EXHAUSTED("Has had several automated nudges and is still drifting"),
    UNREACHABLE_BY_AUTOMATION("No timezone on file, so no automated message can be sent"),
    CLINICAL_CHECK_IN("On GLP-1 medication and has stopped logging"),
    SLIPPING("Activity has dropped off against their own recent pattern");

    private final String description;

    ReasonCode(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
