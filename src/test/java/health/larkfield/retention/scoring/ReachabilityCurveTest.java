package health.larkfield.retention.scoring;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReachabilityCurveTest {

    private final ReachabilityCurve curve = new ReachabilityCurve();

    @Test
    @DisplayName("Peaks in the three-to-five day window where a call can still turn it around")
    void peaksInTheWindow() {
        assertThat(curve.reachability(3)).isEqualTo(1.0);
        assertThat(curve.reachability(4)).isEqualTo(1.0);
        assertThat(curve.reachability(3)).isGreaterThan(curve.reachability(0));
        assertThat(curve.reachability(4)).isGreaterThan(curve.reachability(8));
    }

    @Test
    @DisplayName("Falls to nothing once a member is past the horizon")
    void zeroPastTheHorizon() {
        assertThat(curve.reachability(14)).isZero();
        assertThat(curve.reachability(40)).isZero();
    }

    @Test
    @DisplayName("Decays monotonically after the peak")
    void decaysAfterPeak() {
        double previous = curve.reachability(4);
        for (int day = 5; day <= 20; day++) {
            double current = curve.reachability(day);
            assertThat(current).as("day %d", day).isLessThanOrEqualTo(previous);
            previous = current;
        }
    }
}
