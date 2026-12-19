package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.LocalDate;

@Builder
@Schema(description = """
        The state of the holdout. Without this, "did it work?" has no answer in six weeks.""")
public record MeasurementSummaryDto(
        LocalDate date,
        int holdoutPercent,
        String holdoutScope,
        long membersInHoldout,
        long membersInTreatment,
        @Schema(description = "Engagement in the held-back group, the comparison baseline.")
        double holdoutEngagementRateLast7Days,
        double treatmentEngagementRateLast7Days,
        String note) {
}
