package health.larkfield.retention.scoring;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.ReasonCode;
import health.larkfield.retention.engagement.EngagementSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Ranks members by how many of them a call today would actually keep.
 *
 * <p>The base score is {@code risk of lapsing} multiplied by {@code how reachable they still
 * are}. That product, rather than either half on its own, is the thing worth a coach's
 * half hour. Ranking by disengagement alone fills the list with members who left a fortnight
 * ago; ranking by risk alone does much the same, because risk keeps climbing long after the
 * chance of recovery has gone.
 *
 * <p>A handful of adjustments then reflect things the base arithmetic cannot see: members in
 * the first-week cliff, members who wrote in and were not answered, members for whom
 * automation has already been tried and failed, and GLP-1 members whose silence may be
 * clinical rather than motivational.
 */
@Component
@RequiredArgsConstructor
public class RulesRetentionScorer implements RetentionScorer {

    private final LarkfieldProperties properties;
    private final ReturnProbabilityTable returnProbabilityTable;
    private final ReachabilityCurve reachabilityCurve;
    private final OpenerComposer openerComposer;

    @Override
    public ScoredMember score(EngagementSnapshot snapshot) {
        LarkfieldProperties.Scoring config = properties.getScoring();
        List<ScoredMember.ScoreFactor> factors = new ArrayList<>();

        if (snapshot.neverActivated()) {
            return scoreNeverActivated(snapshot, config, factors);
        }

        int silentDays = snapshot.daysSinceLastActivity();
        int tenureDays = snapshot.tenureDays();

        double lapseRisk = returnProbabilityTable.lapseRisk(silentDays, tenureDays);
        double reachability = reachabilityCurve.reachability(silentDays);
        double score = lapseRisk * reachability;

        factors.add(ScoredMember.ScoreFactor.addition(
                "Risk of lapsing",
                "%d%% of members silent %s at %s do not come back on their own"
                        .formatted(Math.round(lapseRisk * 100), dayWord(silentDays),
                                ReturnProbabilityTable.tenureBucketLabel(tenureDays)),
                lapseRisk));
        factors.add(ScoredMember.ScoreFactor.multiplier(
                "Still reachable",
                reachabilityNote(silentDays),
                reachability));

        boolean fragileTenure = tenureDays >= config.getFragileTenureFromDay()
                && tenureDays <= config.getFragileTenureToDay();
        if (fragileTenure) {
            score *= config.getFragileTenureMultiplier();
            factors.add(ScoredMember.ScoreFactor.multiplier(
                    "First-week cliff",
                    "Day %d: the steepest part of the drop-off".formatted(tenureDays),
                    config.getFragileTenureMultiplier()));
        }

        boolean clinical = snapshot.program().requiresClinicalCare();
        if (clinical) {
            score *= config.getClinicalProgramMultiplier();
            factors.add(ScoredMember.ScoreFactor.multiplier(
                    "GLP-1 programme",
                    "Stopping can mean side effects, which is a conversation rather than a nudge",
                    config.getClinicalProgramMultiplier()));
        }

        boolean automationExhausted =
                snapshot.automatedTouchesLast14() >= config.getAutomationExhaustedTouchThreshold()
                        && silentDays >= 3;
        if (automationExhausted) {
            score *= config.getAutomationExhaustedMultiplier();
            factors.add(ScoredMember.ScoreFactor.multiplier(
                    "Automation has not worked",
                    "%d automated messages in the last fortnight and still drifting"
                            .formatted(snapshot.automatedTouchesLast14()),
                    config.getAutomationExhaustedMultiplier()));
        }

        boolean unreachableByAutomation = !snapshot.hasKnownTimezone();
        if (unreachableByAutomation) {
            score *= config.getNoTimezoneMultiplier();
            factors.add(ScoredMember.ScoreFactor.multiplier(
                    "No automated safety net",
                    "No timezone on file, so every automated message to them is blocked",
                    config.getNoTimezoneMultiplier()));
        }

        boolean awaitingReply = snapshot.awaitingCoachReply()
                && snapshot.daysAwaitingReply() != null
                && snapshot.daysAwaitingReply() <= config.getAwaitingReplyMaxAgeDays();
        if (awaitingReply) {
            score += config.getAwaitingReplyBonus();
            factors.add(ScoredMember.ScoreFactor.addition(
                    "Waiting on us",
                    "Messaged their coach %s ago with no reply".formatted(dayWord(snapshot.daysAwaitingReply())),
                    config.getAwaitingReplyBonus()));
        }

        if (snapshot.daysSinceCoachCall() != null
                && snapshot.daysSinceCoachCall() < config.getRecentCallCooldownDays()) {
            double cooldown = 0.35d;
            score *= cooldown;
            factors.add(ScoredMember.ScoreFactor.multiplier(
                    "Called recently",
                    "A coach already called %s ago".formatted(dayWord(snapshot.daysSinceCoachCall())),
                    cooldown));
        }

        ReasonCode reason = primaryReason(
                snapshot, silentDays, fragileTenure, awaitingReply, automationExhausted,
                unreachableByAutomation, clinical);

        return ScoredMember.builder()
                .snapshot(snapshot)
                .score(round(score))
                .lapseRisk(round(lapseRisk))
                .reachability(round(reachability))
                .primaryReason(reason)
                .reasonHeadline(headline(reason, snapshot, silentDays))
                .reasonDetail(reason.description())
                .factors(factors)
                .suggestedOpener(openerComposer.compose(snapshot, reason))
                .daysLeftInWindow(daysLeftInWindow(silentDays))
                .clinicalHandling(clinical)
                .build();
    }

    private ScoredMember scoreNeverActivated(EngagementSnapshot snapshot,
                                             LarkfieldProperties.Scoring config,
                                             List<ScoredMember.ScoreFactor> factors) {
        double score = snapshot.tenureDays() >= config.getNeverActivatedMinTenureDays()
                ? config.getNeverActivatedScore()
                : 0.0d;
        factors.add(ScoredMember.ScoreFactor.addition(
                "Never started",
                "Enrolled %s ago and has not opened the app once".formatted(dayWord(snapshot.tenureDays())),
                score));

        // The chance of rescuing a non-starter falls away quickly too.
        if (snapshot.tenureDays() > 10) {
            double decay = 0.4d;
            score *= decay;
            factors.add(ScoredMember.ScoreFactor.multiplier(
                    "Stale enrolment",
                    "Enrolled over ten days ago without ever starting",
                    decay));
        }

        return ScoredMember.builder()
                .snapshot(snapshot)
                .score(round(score))
                .lapseRisk(1.0d)
                .reachability(snapshot.tenureDays() > 10 ? 0.4d : 1.0d)
                .primaryReason(ReasonCode.NEVER_ACTIVATED)
                .reasonHeadline("Never opened the app since enrolling %s ago"
                        .formatted(dayWord(snapshot.tenureDays())))
                .reasonDetail(ReasonCode.NEVER_ACTIVATED.description())
                .factors(factors)
                .suggestedOpener(openerComposer.compose(snapshot, ReasonCode.NEVER_ACTIVATED))
                .daysLeftInWindow(null)
                .clinicalHandling(snapshot.program().requiresClinicalCare())
                .build();
    }

    /**
     * One reason per row, chosen in order of what a coach most needs to know before dialling.
     * An unanswered message outranks everything: that is our mistake, not the member's.
     */
    private ReasonCode primaryReason(EngagementSnapshot snapshot, int silentDays,
                                     boolean fragileTenure, boolean awaitingReply,
                                     boolean automationExhausted, boolean unreachableByAutomation,
                                     boolean clinical) {
        if (awaitingReply) {
            return ReasonCode.AWAITING_COACH_REPLY;
        }
        if (fragileTenure && silentDays >= 2) {
            return ReasonCode.SILENT_IN_FRAGILE_WEEK;
        }
        if (clinical && silentDays >= 4) {
            return ReasonCode.CLINICAL_CHECK_IN;
        }
        if (unreachableByAutomation && silentDays >= 3) {
            return ReasonCode.UNREACHABLE_BY_AUTOMATION;
        }
        if (automationExhausted) {
            return ReasonCode.AUTOMATION_EXHAUSTED;
        }
        if (silentDays >= 5) {
            return ReasonCode.WINDOW_CLOSING;
        }
        return ReasonCode.SLIPPING;
    }

    private String headline(ReasonCode reason, EngagementSnapshot snapshot, int silentDays) {
        return switch (reason) {
            case AWAITING_COACH_REPLY -> "Messaged you %s ago and has had no reply"
                    .formatted(dayWord(snapshot.daysAwaitingReply()));
            case SILENT_IN_FRAGILE_WEEK -> "Quiet %s, on day %d of the programme"
                    .formatted(dayWord(silentDays), snapshot.tenureDays());
            case CLINICAL_CHECK_IN -> "On GLP-1 and has logged nothing for %s".formatted(dayWord(silentDays));
            case UNREACHABLE_BY_AUTOMATION -> "Quiet %s and no message can reach them".formatted(dayWord(silentDays));
            case AUTOMATION_EXHAUSTED -> "%d nudges in a fortnight and still quiet %s"
                    .formatted(snapshot.automatedTouchesLast14(), dayWord(silentDays));
            case WINDOW_CLOSING -> "Quiet %s; the window is closing".formatted(dayWord(silentDays));
            case NEVER_ACTIVATED -> "Never opened the app";
            case SLIPPING -> "Quiet %s after logging regularly".formatted(dayWord(silentDays));
        };
    }

    private String reachabilityNote(int silentDays) {
        if (silentDays <= 2) {
            return "Still active, so a call is reassurance rather than rescue";
        }
        if (silentDays <= 5) {
            return "In the window where contact can still turn it around";
        }
        if (silentDays <= 7) {
            return "Window nearly shut: self-return has already collapsed";
        }
        return "Long gone by the usual pattern; win-back messaging is the cheaper bet";
    }

    /** Six days is where self-return collapses from 50% to 22%. */
    private Integer daysLeftInWindow(int silentDays) {
        int closesAt = 6;
        return silentDays >= closesAt ? 0 : closesAt - silentDays;
    }

    private static String dayWord(Integer days) {
        if (days == null) {
            return "some time";
        }
        return days == 0 ? "today" : days == 1 ? "a day" : days + " days";
    }

    private static double round(double value) {
        return Math.round(value * 10_000d) / 10_000d;
    }
}
