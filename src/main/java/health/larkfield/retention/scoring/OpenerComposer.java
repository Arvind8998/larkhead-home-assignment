package health.larkfield.retention.scoring;

import health.larkfield.retention.domain.enums.Program;
import health.larkfield.retention.domain.enums.ReasonCode;
import health.larkfield.retention.engagement.EngagementSnapshot;
import org.springframework.stereotype.Component;

/**
 * Suggests how to open the call.
 *
 * <p>Deliberately plain sentences a coach can say out loud, not scripts. Three rules shaped
 * them:
 * <ul>
 *   <li>Never lead with the lapse. "I noticed you have not logged in five days" opens with
 *       an accusation, and a member who already feels they are failing hangs up.</li>
 *   <li>For GLP-1 members, ask about how the medication is sitting with them before
 *       anything about logging. Silence on that programme can mean nausea, a dose change or
 *       a prescription that never arrived, and treating it as lost motivation is both wrong
 *       and unkind. The coach asks; we do not guess, and the app never says it.</li>
 *   <li>When we are the ones who dropped the thread, say so first.</li>
 * </ul>
 */
@Component
public class OpenerComposer {

    public String compose(EngagementSnapshot snapshot, ReasonCode reason) {
        if (reason == ReasonCode.AWAITING_COACH_REPLY) {
            return apologyOpener(snapshot);
        }
        if (snapshot.program() == Program.GLP1) {
            return glp1Opener(snapshot, reason);
        }
        return switch (reason) {
            case AWAITING_COACH_REPLY -> apologyOpener(snapshot);

            case NEVER_ACTIVATED -> """
                    They signed up %s ago and have never opened the app, so assume nothing \
                    has been set up. "I wanted to catch you before you get going — what made \
                    you sign up?" Then offer to walk through the first setup on the call."""
                    .formatted(dayWord(snapshot.tenureDays()));

            case SILENT_IN_FRAGILE_WEEK -> """
                    They are on day %d and the first fortnight is where this is won or lost. \
                    "You are a week or so in — how is it fitting around your actual week?" \
                    Look for the practical obstacle rather than the motivation."""
                    .formatted(snapshot.tenureDays());

            case UNREACHABLE_BY_AUTOMATION -> """
                    No timezone on file, so this call is the only contact they can get from \
                    us. Open normally, and before you hang up confirm where they are based so \
                    reminders start reaching them.""";

            case AUTOMATION_EXHAUSTED -> """
                    They have had %d automated messages in a fortnight and ignored all of \
                    them, so do not repeat the nudge. "I will keep this short — is the app \
                    useful to you, or is it just noise at the moment?" A straight answer here \
                    is worth more than another reminder."""
                    .formatted(snapshot.automatedTouchesLast14());

            case WINDOW_CLOSING -> """
                    Quiet %s, which is about the point members stop coming back. Low key: \
                    "No agenda, I just did not want you to drift off without us having \
                    spoken." Ask what got in the way and agree one small thing for this week."""
                    .formatted(dayWord(snapshot.daysSinceLastActivity()));

            case CLINICAL_CHECK_IN, SLIPPING -> """
                    They were logging regularly and have been quiet %s. "You had a good run \
                    going and then it went quiet — what changed?" Treat the break as normal, \
                    because it is."""
                    .formatted(dayWord(snapshot.daysSinceLastActivity()));
        };
    }

    /**
     * When we have left someone waiting, the apology comes first whatever else is true.
     *
     * <p>For a GLP-1 member it does not come <em>instead</em> of the medication question,
     * though — which is what an earlier version of this did, and what two tests caught by
     * contradicting each other. One asserted the apology leads; the other asserted every
     * GLP-1 opener raises the medication. Both are right. A member on GLP-1 who wrote in and
     * heard nothing for a week is the most concerning row on the list, not the least: the
     * silence may be nausea or a prescription that never arrived, and the fact that we
     * ignored them does not make that less likely. So the coach apologises, answers what was
     * asked, and still checks the medication before the call ends.
     */
    private String apologyOpener(EngagementSnapshot snapshot) {
        String apology = """
                Open with the apology: "I am sorry, you messaged me %s ago and I have not got \
                back to you — I have your message in front of me now." Answer what they \
                actually asked before anything else."""
                .formatted(dayWord(snapshot.daysAwaitingReply()));

        if (snapshot.program() != Program.GLP1) {
            return apology;
        }
        return apology + """
                 Then, before you finish: they are on GLP-1 and we have been out of touch, so \
                ask how the medication is sitting with them — any side effects, and whether \
                they can still get hold of it.""";
    }

    private String glp1Opener(EngagementSnapshot snapshot, ReasonCode reason) {
        // The trailing space is escaped: a text block strips trailing whitespace per line,
        // which ran this sentence straight into the next one.
        String lead = """
                GLP-1 member, so lead with the medication, not the logging: "How are you \
                getting on with the medication — any side effects, and are you still able to \
                get hold of it?"\s""";
        return switch (reason) {
            case NEVER_ACTIVATED -> lead + """
                    They have never opened the app, so they may also not have started the \
                    medication. Establish that before anything about the app.""";
            case SILENT_IN_FRAGILE_WEEK -> lead + ("""
                    They are only on day %d. Nausea in the first weeks is common and is the \
                    likeliest reason someone goes quiet this early. If it is clinical, book \
                    the clinical team rather than coaching them through it."""
                    .formatted(snapshot.tenureDays()));
            default -> lead + ("""
                    They have logged nothing for %s. If the medication is the problem, hand \
                    it to the clinical team; if it is not, pick up the coaching from there."""
                    .formatted(dayWord(snapshot.daysSinceLastActivity())));
        };
    }

    private static String dayWord(Integer days) {
        if (days == null) {
            return "some time";
        }
        return days == 0 ? "today" : days == 1 ? "a day" : days + " days";
    }
}
