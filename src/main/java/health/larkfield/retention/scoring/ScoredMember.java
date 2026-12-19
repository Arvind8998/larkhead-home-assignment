package health.larkfield.retention.scoring;

import health.larkfield.retention.domain.enums.ReasonCode;
import health.larkfield.retention.engagement.EngagementSnapshot;
import lombok.Builder;

import java.util.List;

/**
 * A member with their priority and, more importantly, the reasoning behind it.
 *
 * <p>The score is never shown to a coach on its own. A number nobody can argue with is a
 * number nobody trusts, so every row carries the factors that produced it.
 */
@Builder
public record ScoredMember(
        EngagementSnapshot snapshot,
        double score,
        double lapseRisk,
        double reachability,
        ReasonCode primaryReason,
        String reasonHeadline,
        String reasonDetail,
        List<ScoreFactor> factors,
        String suggestedOpener,
        /** Days left before this member passes out of the window where a call still helps. */
        Integer daysLeftInWindow,
        boolean clinicalHandling
) {

    public String memberId() {
        return snapshot.memberId();
    }

    public String coachId() {
        return snapshot.coachId();
    }

    /** One line of arithmetic, named, for the explanation panel. */
    @Builder
    public record ScoreFactor(String label, String detail, double multiplier, double contribution) {

        public static ScoreFactor multiplier(String label, String detail, double multiplier) {
            return new ScoreFactor(label, detail, multiplier, 0.0d);
        }

        public static ScoreFactor addition(String label, String detail, double contribution) {
            return new ScoreFactor(label, detail, 1.0d, contribution);
        }
    }
}
