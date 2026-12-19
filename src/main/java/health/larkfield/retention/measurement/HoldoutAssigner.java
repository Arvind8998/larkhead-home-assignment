package health.larkfield.retention.measurement;

import health.larkfield.retention.config.LarkfieldProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Decides, deterministically and without storing anything, whether a member sits in the
 * measurement holdout.
 *
 * <p>The head of product will ask in six weeks whether this worked. The honest answer
 * requires a group that did not get the intervention, and the comparison is only fair if
 * membership was fixed before anyone saw the results. Hashing the member id with a fixed
 * salt gives a stable, reproducible split with no state to drift: the same member is in or
 * out on every run, every restart, and in every environment.
 */
@Component
@RequiredArgsConstructor
public class HoldoutAssigner {

    private final LarkfieldProperties properties;

    public boolean isHeldOut(String memberId) {
        int percent = properties.getMeasurement().getHoldoutPercent();
        if (percent <= 0) {
            return false;
        }
        return bucketOf(memberId) < percent;
    }

    /** Whether the holdout also withholds coach calls, not only automated messages. */
    public boolean holdoutAppliesToCalls() {
        return properties.getMeasurement().getHoldoutScope() == LarkfieldProperties.HoldoutScope.ALL;
    }

    /** Stable bucket in [0, 100). */
    int bucketOf(String memberId) {
        byte[] digest = sha256(properties.getMeasurement().getHoldoutSalt() + ":" + memberId);
        int value = ((digest[0] & 0xFF) << 16) | ((digest[1] & 0xFF) << 8) | (digest[2] & 0xFF);
        return Math.floorMod(value, 100);
    }

    private static byte[] sha256(String input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required but unavailable", e);
        }
    }
}
