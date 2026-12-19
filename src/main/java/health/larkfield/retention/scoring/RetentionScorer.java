package health.larkfield.retention.scoring;

import health.larkfield.retention.engagement.EngagementSnapshot;

/**
 * Turns a member snapshot into a priority with its reasoning.
 *
 * <p>Behind an interface because this is the part that will change most often. The rules
 * version is explicit and arguable; once the holdout has produced six weeks of evidence, a
 * fitted model can be dropped in behind the same contract without touching the list, the
 * web view, or the outreach path.
 */
public interface RetentionScorer {

    ScoredMember score(EngagementSnapshot snapshot);
}
