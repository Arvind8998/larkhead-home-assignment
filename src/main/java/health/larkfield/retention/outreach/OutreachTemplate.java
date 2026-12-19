package health.larkfield.retention.outreach;

import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.Program;

import java.util.Set;

/**
 * The automated messages this engine is allowed to send.
 *
 * <p>Everything here is {@link MessageCategory#ENGAGEMENT}. Marketing to someone who is
 * quietly dropping out of a health programme is how an opt-out is earned, and an opt-out is
 * permanent — the brief's own data has 167 SMS opt-outs already. Nothing here is
 * {@code CLINICAL} either: this engine does not send clinical content, because no clinician
 * has approved it.
 *
 * <p>GLP-1 members get a restricted set. No streak congratulations, no weight prompts, no
 * cheerfulness about progress — someone who has stopped logging because the medication is
 * making them unwell should not receive a chirpy nudge about their weigh-in.
 */
public enum OutreachTemplate {

    ACTIVATION_SETUP(
            "activation_setup",
            MessageCategory.ENGAGEMENT,
            Set.of(Program.WEIGHT, Program.GLP1, Program.GI),
            "A short nudge to finish setting up, for members who enrolled but never started."),

    GENTLE_RECONNECT(
            "gentle_reconnect",
            MessageCategory.ENGAGEMENT,
            Set.of(Program.WEIGHT, Program.GLP1, Program.GI),
            "Low-key check-in after a few quiet days. No streaks, no progress talk."),

    MEAL_LOG_NUDGE(
            "meal_log_nudge",
            MessageCategory.ENGAGEMENT,
            Set.of(Program.WEIGHT, Program.GI),
            "Prompt to log a meal. Withheld from GLP-1 members."),

    COACH_INTRO(
            "coach_intro",
            MessageCategory.ENGAGEMENT,
            Set.of(Program.WEIGHT, Program.GLP1, Program.GI),
            "Reminder that a named human coach is attached to the account."),

    WINBACK_NO_PRESSURE(
            "winback_no_pressure",
            MessageCategory.ENGAGEMENT,
            Set.of(Program.WEIGHT, Program.GLP1, Program.GI),
            "One low-frequency message for members who have been gone over a week.");

    private final String templateId;
    private final MessageCategory category;
    private final Set<Program> programs;
    private final String purpose;

    OutreachTemplate(String templateId, MessageCategory category, Set<Program> programs, String purpose) {
        this.templateId = templateId;
        this.category = category;
        this.programs = programs;
        this.purpose = purpose;
    }

    public String templateId() {
        return templateId;
    }

    public MessageCategory category() {
        return category;
    }

    public String purpose() {
        return purpose;
    }

    public boolean allowedFor(Program program) {
        return programs.contains(program);
    }
}
