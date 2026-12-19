package health.larkfield.retention.web.dto;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.enums.PolicyDecision;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;

@Builder
@Schema(description = "What we intended to send one member, and what the policy service said.")
public record OutreachAttemptDto(
        Long id,
        String memberId,
        Channel channel,
        MessageCategory category,
        String templateId,
        Instant sendAt,
        PolicyDecision policyDecision,
        String policyReason,
        OutreachOutcome outcome,
        String suppressionReason) {
}
