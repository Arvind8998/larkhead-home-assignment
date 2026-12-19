package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

@Builder
@Schema(description = """
        Per-client engagement, so a change in approach is visible per client before it
        reaches a renewal conversation.""")
public record ClientEngagementDto(
        String clientId,
        String clientName,
        long activeMembers,
        long engagedLast7Days,
        double engagementRateLast7Days,
        long engagedLast14Days,
        double engagementRateLast14Days,
        long atRisk,
        long inMeasurementHoldout) {
}
