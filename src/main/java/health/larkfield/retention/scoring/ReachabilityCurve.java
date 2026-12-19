package health.larkfield.retention.scoring;

import org.springframework.stereotype.Component;

/**
 * How much of a member is left to reach.
 *
 * <p>Risk alone would send coaches after the people who have been gone longest, and those
 * are exactly the people a call will not bring back: once someone has been silent a
 * fortnight, fewer than one in two hundred returns, and there is no evidence a phone call
 * changes that. This curve is the second half of the ranking — it discounts risk by how
 * plausibly a conversation today still matters.
 *
 * <p>Unlike {@link ReturnProbabilityTable}, these numbers are an assumption, not a
 * measurement. The extract contains no credible lift from either calls or automated
 * messages, so nothing in it can tell us how recoverable a lapsed member is. That is
 * precisely why the holdout exists: after six weeks it replaces this curve with evidence.
 */
@Component
public class ReachabilityCurve {

    private static final double[] BY_DAYS_SILENT = {
            0.55, // 0 — still here; a call is reassurance, not rescue
            0.70, // 1
            0.88, // 2
            1.00, // 3 — the sweet spot: real risk, still clearly reachable
            1.00, // 4
            0.95, // 5
            0.60, // 6 — self-return has already collapsed
            0.35, // 7
            0.22, // 8
            0.15, // 9
            0.10, // 10
            0.07, // 11
            0.05, // 12
            0.04  // 13
    };

    /** Zero beyond the last entry: those members belong in win-back, not on a call list. */
    public double reachability(int daysSilent) {
        if (daysSilent < 0) {
            return BY_DAYS_SILENT[0];
        }
        if (daysSilent >= BY_DAYS_SILENT.length) {
            return 0.0d;
        }
        return BY_DAYS_SILENT[daysSilent];
    }
}
