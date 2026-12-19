package health.larkfield.retention.policy;

import com.fasterxml.jackson.annotation.JsonProperty;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MessageCategory;

import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * Request body for {@code POST /check} on the contact-policy service.
 *
 * <p>Shaped by the other team's contract, not ours: lower-case channel and category, and an
 * ISO-8601 instant. Kept as its own type so their wire format never leaks into our domain.
 */
public record PolicyCheckRequest(
        @JsonProperty("member_id") String memberId,
        @JsonProperty("channel") String channel,
        @JsonProperty("category") String category,
        @JsonProperty("send_at") String sendAt) {

    public static PolicyCheckRequest of(String memberId, Channel channel,
                                        MessageCategory category, Instant sendAt) {
        if (!channel.isAutomated()) {
            throw new IllegalArgumentException(
                    "The contact-policy service only governs automated channels, not " + channel);
        }
        return new PolicyCheckRequest(
                memberId,
                channel.wireValue(),
                category.wireValue(),
                DateTimeFormatter.ISO_INSTANT.format(sendAt.truncatedTo(java.time.temporal.ChronoUnit.SECONDS)));
    }
}
