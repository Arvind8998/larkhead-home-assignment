package health.larkfield.retention.scoring;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the shape of the curve the whole product rests on. If these stop holding, the
 * ranking is no longer saying what the data said.
 */
class ReturnProbabilityTableTest {

    private final ReturnProbabilityTable table = new ReturnProbabilityTable();

    @Test
    @DisplayName("Self-return collapses between five and seven days of silence")
    void theCliff() {
        double atFive = table.returnProbability(5, 10);
        double atSix = table.returnProbability(6, 10);
        double atSeven = table.returnProbability(7, 10);

        assertThat(atFive).isGreaterThan(0.15);
        assertThat(atSix).isLessThan(atFive / 2);
        assertThat(atSeven).isLessThan(0.10);
    }

    @Test
    @DisplayName("Return probability never increases as silence lengthens")
    void monotonic() {
        for (int tenure : new int[]{2, 5, 10, 20, 40}) {
            double previous = 1.0d;
            for (int silent = 0; silent <= 20; silent++) {
                double current = table.returnProbability(silent, tenure);
                assertThat(current)
                        .as("tenure %d, silent %d", tenure, silent)
                        .isLessThanOrEqualTo(previous + 1e-9);
                previous = current;
            }
        }
    }

    @Test
    @DisplayName("A new member's silence is far more serious than an established member's")
    void tenureChangesEverything() {
        assertThat(table.returnProbability(3, 5))
                .isLessThan(table.returnProbability(3, 40) / 2);
    }

    @Test
    @DisplayName("Beyond a fortnight almost nobody comes back")
    void beyondAFortnight() {
        assertThat(table.returnProbability(14, 20)).isLessThan(0.01);
        assertThat(table.returnProbability(60, 20)).isLessThan(0.01);
    }

    @Test
    @DisplayName("Risk is the complement of return")
    void riskIsComplement() {
        assertThat(table.lapseRisk(4, 10))
                .isCloseTo(1 - table.returnProbability(4, 10), org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    @DisplayName("Tenure buckets match the ones the analysis measured")
    void buckets() {
        assertThat(ReturnProbabilityTable.tenureBucket(0)).isZero();
        assertThat(ReturnProbabilityTable.tenureBucket(3)).isZero();
        assertThat(ReturnProbabilityTable.tenureBucket(4)).isEqualTo(1);
        assertThat(ReturnProbabilityTable.tenureBucket(7)).isEqualTo(1);
        assertThat(ReturnProbabilityTable.tenureBucket(14)).isEqualTo(2);
        assertThat(ReturnProbabilityTable.tenureBucket(30)).isEqualTo(3);
        assertThat(ReturnProbabilityTable.tenureBucket(31)).isEqualTo(4);
    }
}
