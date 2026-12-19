package health.larkfield.retention.web.dto;

import health.larkfield.retention.domain.enums.ReasonCode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

@Builder
@Schema(description = "A row on a coach's morning list: who, why, and how to open.")
public record CallCandidateDto(
        int rank,
        MemberSummaryDto member,
        double score,
        @Schema(description = "Chance they lapse with no contact, from the observed return curve.")
        double lapseRisk,
        @Schema(description = "How much of them is still reachable by a call today.")
        double reachability,
        ReasonCode reasonCode,
        String reasonHeadline,
        String reasonDetail,
        @Schema(description = "Days before this member passes out of the recoverable window.")
        Integer daysLeftInWindow,
        @Schema(description = "True for GLP-1 members: lead with the medication, not the logging.")
        boolean clinicalHandling,
        String suggestedOpener,
        List<ScoreFactorDto> factors) {
}
