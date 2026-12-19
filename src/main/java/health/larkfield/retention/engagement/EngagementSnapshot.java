package health.larkfield.retention.engagement;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.enums.Program;
import lombok.Builder;

import java.time.Instant;
import java.util.Set;

/**
 * Everything the scorer and the outreach planner know about one member at one moment.
 *
 * <p>This is deliberately a flat, immutable value rather than a graph of entities. Scoring
 * reads nothing but this, so the same ranking code works whether the numbers were computed
 * here from CSVs or handed over by a warehouse job once the member base is ten times larger.
 */
@Builder
public record EngagementSnapshot(

        String memberId,
        String clientId,
        String clientName,
        Program program,
        MemberStatus status,
        Instant enrolledAt,
        String timezone,
        String deviceOs,
        String coachId,

        /** Whole days since enrolment at the moment being scored. */
        int tenureDays,

        /**
         * Whole days since the member's last app activity, or {@code null} if they have never
         * done anything at all. Null and zero mean very different things here.
         */
        Integer daysSinceLastActivity,
        Instant lastActivityAt,

        int activeDaysLast7,
        int activeDaysLast14,
        int eventsLast7,
        int trackingActionsLast7,
        int activeDaysFirstThreeDays,

        /** Set when the last message in the coach thread came from the member. */
        boolean awaitingCoachReply,
        Instant lastInboundMessageAt,
        Integer daysAwaitingReply,

        Instant lastCoachCallAt,
        Integer daysSinceCoachCall,

        int automatedTouchesLast14,
        Instant lastAutomatedTouchAt,

        /** Channels the member has most recently opted out of. */
        Set<Channel> optedOutChannels,

        /** True when this member is in the measurement holdout. */
        boolean heldOut
) {

    public boolean neverActivated() {
        return daysSinceLastActivity == null;
    }

    public boolean hasKnownTimezone() {
        return timezone != null && !timezone.isBlank();
    }

    /** Silence in days, treating "never active" as silence since enrolment. */
    public int effectiveSilenceDays() {
        return daysSinceLastActivity == null ? tenureDays : daysSinceLastActivity;
    }

    public boolean optedOut(Channel channel) {
        return optedOutChannels != null && optedOutChannels.contains(channel);
    }
}
