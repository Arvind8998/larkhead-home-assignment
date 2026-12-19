package health.larkfield.retention.scoring;

import org.springframework.stereotype.Component;

/**
 * How likely a member is to come back on their own, with no contact from us.
 *
 * <p>Measured from the eight weeks of extract: for every member-day in the window, how long
 * the member had been silent, and whether they did anything in the following seven days.
 * The analysis that produced these numbers is in {@code analysis/} and the figures are in
 * {@code docs/FINDINGS.md}.
 *
 * <p>Two things in this table drive the whole product:
 * <ul>
 *   <li>Self-return collapses between five and seven days of silence — 50%, then 22%, then
 *       10%. That is the window a call has to land in.</li>
 *   <li>At the same length of silence, a member in their first week is far more likely to be
 *       gone for good than an established one. Three days quiet on day five means something
 *       quite different from three days quiet on day forty.</li>
 * </ul>
 *
 * <p>Held as a lookup rather than a fitted curve on purpose: a coach can be shown the row
 * that put a member on their list, and anyone can check it against the data.
 *
 * <h2>Why these are not the raw measured rates</h2>
 *
 * <p>The first version of this table was transcribed cell by cell from the measurement, and
 * it was wrong in a way that is worth recording. Some cells rest on a handful of
 * observations — a member in their first week who has been silent seven days is nearly a
 * contradiction, so that cell held fifteen rows — and the noise in them made the curve rise
 * as silence lengthened. At tenure 4&ndash;7 it read 0.367 at three days, 0.333 at four, then
 * <em>0.411</em> at five. A member going quiet for longer cannot become likelier to come
 * back; that was sampling noise being read as signal, and it would have pushed genuinely
 * fragile first-week members down the list. A unit test caught five such inversions.
 *
 * <p>{@code analysis/rebuild_table.py} rebuilds these numbers with three corrections: cells
 * with fewer than fifty observations fall back to the all-tenure curve for that level of
 * silence, which has thousands behind it; cells that cannot occur at all — silent longer than
 * the member has been enrolled — take the population rate rather than reading as zero; and
 * each column is then fitted non-increasing by pool-adjacent-violators, weighted by support,
 * so any residual wobble resolves toward the better-supported neighbour.
 *
 * <p>The effect on the product is small, which is the point: the day's list moves from 372
 * calls to 375 and the mean lapse risk of those called is unchanged at 0.54. The corrections
 * were all in thin cells that barely arise. What changed is that the table now says something
 * that can be true.
 */
@Component
public class ReturnProbabilityTable {

    /** Rows are days of silence 0..14+, columns are tenure buckets. */
    private static final double[][] RETURN_WITHIN_7_DAYS = {
            //  0-3 days   4-7 days   8-14 days  15-30 days  31+ days
            {0.969, 0.881, 0.974, 0.995, 0.987}, // silent 0 days
            {0.923, 0.643, 0.918, 0.992, 0.985}, // 1
            {0.818, 0.477, 0.818, 0.986, 0.985}, // 2
            {0.758, 0.373, 0.656, 0.980, 0.985}, // 3
            {0.665, 0.373, 0.409, 0.967, 0.985}, // 4
            {0.498, 0.373, 0.207, 0.908, 0.984}, // 5
            {0.220, 0.373, 0.071, 0.590, 0.947}, // 6
            {0.101, 0.101, 0.045, 0.254, 0.101}, // 7
            {0.076, 0.076, 0.042, 0.138, 0.076}, // 8
            {0.060, 0.060, 0.037, 0.089, 0.060}, // 9
            {0.041, 0.041, 0.037, 0.029, 0.041}, // 10
            {0.030, 0.030, 0.037, 0.016, 0.030}, // 11
            {0.025, 0.025, 0.037, 0.013, 0.025}, // 12
            {0.021, 0.021, 0.021, 0.013, 0.021}, // 13
            {0.005, 0.005, 0.005, 0.005, 0.005}  // 14 or more
    };

    /**
     * Probability the member returns unaided within seven days.
     *
     * @param daysSilent whole days since the last app activity
     * @param tenureDays whole days since enrolment
     */
    public double returnProbability(int daysSilent, int tenureDays) {
        int row = Math.min(Math.max(daysSilent, 0), RETURN_WITHIN_7_DAYS.length - 1);
        return RETURN_WITHIN_7_DAYS[row][tenureBucket(tenureDays)];
    }

    /** The complement: the chance we lose them if nothing happens. */
    public double lapseRisk(int daysSilent, int tenureDays) {
        return 1.0d - returnProbability(daysSilent, tenureDays);
    }

    static int tenureBucket(int tenureDays) {
        if (tenureDays <= 3) {
            return 0;
        }
        if (tenureDays <= 7) {
            return 1;
        }
        if (tenureDays <= 14) {
            return 2;
        }
        if (tenureDays <= 30) {
            return 3;
        }
        return 4;
    }

    static String tenureBucketLabel(int tenureDays) {
        return switch (tenureBucket(tenureDays)) {
            case 0 -> "days 0-3";
            case 1 -> "days 4-7";
            case 2 -> "days 8-14";
            case 3 -> "days 15-30";
            default -> "day 31+";
        };
    }
}
