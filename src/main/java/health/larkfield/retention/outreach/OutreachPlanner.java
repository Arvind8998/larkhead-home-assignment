package health.larkfield.retention.outreach;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.enums.Program;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.repository.OutreachAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.DateTimeException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Decides who gets an automated message, on what channel, and when it should land.
 *
 * <p>This is where the head of operations' instinct — touch everyone who is slipping — meets
 * the data. We do touch nearly everyone who is slipping. We stop at the point where the
 * extract says a message changes nothing: past about a fortnight of silence, fewer than one
 * member in two hundred comes back, and the only reliable effect of messaging that group is
 * to convert them into permanent opt-outs. An opt-out costs every future campaign, including
 * the clinical ones.
 */
@Component
@RequiredArgsConstructor
public class OutreachPlanner {

    private final LarkfieldProperties properties;
    private final ChannelSelector channelSelector;
    private final OutreachAttemptRepository attemptRepository;

    /**
     * @param snapshots       everyone eligible on the day
     * @param calledMemberIds members a coach is already calling; they never also get a message
     */
    @Transactional(readOnly = true)
    public List<OutreachPlan> plan(List<EngagementSnapshot> snapshots,
                                   Set<String> calledMemberIds,
                                   LocalDate date) {
        LarkfieldProperties.Outreach config = properties.getOutreach();
        Instant dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant();

        Set<String> recentlyMessaged = Set.copyOf(attemptRepository.findMembersSentSince(
                dayStart.minus(Duration.ofDays(config.getMinDaysBetweenEngineMessages()))));
        Set<String> recentWinbacks = Set.copyOf(attemptRepository.findMembersSentSince(
                dayStart.minus(Duration.ofDays(config.getMinDaysBetweenWinbackMessages()))));

        return snapshots.stream()
                .map(s -> planOne(s, calledMemberIds, recentlyMessaged, recentWinbacks, date, config))
                .filter(Optional::isPresent)
                .map(Optional::get)
                .limit(config.getMaxMessagesPerRun())
                .toList();
    }

    private Optional<OutreachPlan> planOne(EngagementSnapshot snapshot,
                                           Set<String> calledMemberIds,
                                           Set<String> recentlyMessaged,
                                           Set<String> recentWinbacks,
                                           LocalDate date,
                                           LarkfieldProperties.Outreach config) {
        // A coach is calling them today. A text on top of that is noise, and it would also
        // close the member's frequency window before the coach's follow-up could use it.
        if (calledMemberIds.contains(snapshot.memberId())) {
            return Optional.empty();
        }

        int silence = snapshot.effectiveSilenceDays();
        boolean activation = snapshot.neverActivated() && snapshot.tenureDays() <= 5;

        if (!activation) {
            if (silence < config.getMinGapDays()) {
                return Optional.empty();   // still active; leave them alone
            }
            if (silence > config.getMaxGapDays()) {
                return Optional.of(OutreachPlan.suppressed(snapshot,
                        OutreachOutcome.SUPPRESSED_BY_ENGINE,
                        "Silent %d days: beyond the point where messaging recovers members"
                                .formatted(silence)));
            }
        }

        if (snapshot.heldOut()) {
            return Optional.of(OutreachPlan.suppressed(snapshot,
                    OutreachOutcome.HELD_OUT,
                    "In the measurement holdout so the effect of outreach can be read in six weeks"));
        }

        boolean winback = silence >= config.getWinbackGapThresholdDays();
        if (winback && recentWinbacks.contains(snapshot.memberId())) {
            return Optional.of(OutreachPlan.suppressed(snapshot,
                    OutreachOutcome.SUPPRESSED_BY_ENGINE,
                    "Win-back cadence: already messaged in the last %d days"
                            .formatted(config.getMinDaysBetweenWinbackMessages())));
        }
        if (!winback && recentlyMessaged.contains(snapshot.memberId())) {
            return Optional.of(OutreachPlan.suppressed(snapshot,
                    OutreachOutcome.SUPPRESSED_BY_ENGINE,
                    "Our own cadence: messaged in the last %d days"
                            .formatted(config.getMinDaysBetweenEngineMessages())));
        }

        // No timezone means the policy service blocks every send. Asking anyway would be a
        // guaranteed block, so we skip the call and the scorer raises them for a human instead.
        if (!snapshot.hasKnownTimezone()) {
            return Optional.of(OutreachPlan.suppressed(snapshot,
                    OutreachOutcome.SUPPRESSED_BY_ENGINE,
                    "No timezone on file: every automated message is blocked, needs a coach"));
        }

        Optional<Channel> channel = channelSelector.select(snapshot);
        if (channel.isEmpty()) {
            return Optional.of(OutreachPlan.suppressed(snapshot,
                    OutreachOutcome.SUPPRESSED_BY_ENGINE,
                    "Opted out of every automated channel"));
        }

        OutreachTemplate template = chooseTemplate(snapshot, activation, winback);
        Instant sendAt = localSendTime(snapshot, date, config);

        return Optional.of(OutreachPlan.builder()
                .snapshot(snapshot)
                .channel(channel.get())
                .template(template)
                .sendAt(sendAt)
                .build());
    }

    private OutreachTemplate chooseTemplate(EngagementSnapshot snapshot,
                                            boolean activation,
                                            boolean winback) {
        if (activation) {
            return OutreachTemplate.ACTIVATION_SETUP;
        }
        if (winback) {
            return OutreachTemplate.WINBACK_NO_PRESSURE;
        }
        // GLP-1 members never get logging or progress prompts; a quiet week on that
        // programme may be a medication problem, and a nudge about meals reads badly.
        if (snapshot.program() == Program.GLP1) {
            return OutreachTemplate.GENTLE_RECONNECT;
        }
        if (snapshot.tenureDays() <= 7) {
            return OutreachTemplate.COACH_INTRO;
        }
        return OutreachTemplate.MEAL_LOG_NUDGE.allowedFor(snapshot.program())
                ? OutreachTemplate.MEAL_LOG_NUDGE
                : OutreachTemplate.GENTLE_RECONNECT;
    }

    /**
     * Mid-morning in the member's own timezone, which keeps us clear of the policy service's
     * quiet hours (21:00–08:00 local) without having to model them twice.
     */
    private Instant localSendTime(EngagementSnapshot snapshot, LocalDate date,
                                  LarkfieldProperties.Outreach config) {
        try {
            ZoneId zone = ZoneId.of(snapshot.timezone());
            return date.atTime(config.getPreferredLocalSendTime()).atZone(zone).toInstant();
        } catch (DateTimeException e) {
            // Unparseable zone behaves like a missing one; policy would block it anyway.
            return date.atTime(config.getPreferredLocalSendTime()).atZone(ZoneOffset.UTC).toInstant();
        }
    }
}
