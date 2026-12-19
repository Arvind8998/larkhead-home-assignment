package health.larkfield.retention.outreach;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.engagement.EngagementSnapshot;
import lombok.Builder;

import java.time.Instant;

/**
 * One member's intended message, decided before the policy service is asked.
 *
 * <p>A plan either carries a message to put to policy, or carries the reason we decided not
 * to ask at all. Both are recorded: "we suppressed 400 of these ourselves and policy blocked
 * another 120 on quiet hours" is the answer operations will want in week two, and it cannot
 * be reconstructed later from a log line.
 */
@Builder
public record OutreachPlan(
        EngagementSnapshot snapshot,
        Channel channel,
        OutreachTemplate template,
        Instant sendAt,
        /** Set only when the engine ruled the member out before asking policy. */
        OutreachOutcome suppressedAs,
        String suppressionReason) {

    public static OutreachPlan suppressed(EngagementSnapshot snapshot,
                                          OutreachOutcome outcome,
                                          String reason) {
        return OutreachPlan.builder()
                .snapshot(snapshot)
                .suppressedAs(outcome)
                .suppressionReason(reason)
                .build();
    }

    public boolean readyToCheck() {
        return suppressedAs == null;
    }

    public String memberId() {
        return snapshot.memberId();
    }
}
