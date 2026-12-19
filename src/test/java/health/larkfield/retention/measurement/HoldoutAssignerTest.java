package health.larkfield.retention.measurement;

import health.larkfield.retention.config.LarkfieldProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The holdout is the only thing that will answer "did this work?" in six weeks, so it has to
 * be stable across restarts and genuinely close to the configured share.
 */
class HoldoutAssignerTest {

    private HoldoutAssigner assigner(int percent) {
        LarkfieldProperties properties = new LarkfieldProperties();
        properties.getMeasurement().setHoldoutPercent(percent);
        return new HoldoutAssigner(properties);
    }

    @Test
    @DisplayName("The same member is always on the same side of the split")
    void deterministic() {
        HoldoutAssigner first = assigner(10);
        HoldoutAssigner second = assigner(10);

        IntStream.rangeClosed(1, 500)
                .mapToObj("M%05d"::formatted)
                .forEach(id -> assertThat(first.isHeldOut(id)).isEqualTo(second.isHeldOut(id)));
    }

    @Test
    @DisplayName("Lands within a point or two of the configured share over 5,000 members")
    void roughlyTheRightSize() {
        HoldoutAssigner assigner = assigner(10);

        long held = IntStream.rangeClosed(1, 5_000)
                .mapToObj("M%05d"::formatted)
                .filter(assigner::isHeldOut)
                .count();

        assertThat(held / 5_000.0 * 100).isBetween(8.0, 12.0);
    }

    @Test
    @DisplayName("Zero percent holds nobody back")
    void canBeTurnedOff() {
        HoldoutAssigner assigner = assigner(0);

        assertThat(IntStream.rangeClosed(1, 1_000)
                .mapToObj("M%05d"::formatted)
                .anyMatch(assigner::isHeldOut)).isFalse();
    }

    @Test
    @DisplayName("Buckets are spread across the range rather than clumped")
    void bucketsAreSpread() {
        HoldoutAssigner assigner = assigner(10);

        long distinct = IntStream.rangeClosed(1, 1_000)
                .mapToObj("M%05d"::formatted)
                .map(assigner::bucketOf)
                .distinct()
                .count();

        assertThat(distinct).isGreaterThan(90);
    }

    @Test
    @DisplayName("By default the holdout withholds messages but not coach calls")
    void defaultScope() {
        assertThat(assigner(10).holdoutAppliesToCalls()).isFalse();
    }
}
