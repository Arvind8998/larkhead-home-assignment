package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

@Builder
@Schema(description = "One coach's calls for one day, with an account of everyone left off.")
public record MorningListResponse(
        String coachId,
        LocalDate date,
        int callCapacity,
        int caseloadSize,
        @Schema(description = """
                The bar a member must clear to earn a call. The list stops at the bar rather
                than filling the day, so every row is worth the coach's time.""")
        double callThreshold,
        @Schema(description = "Call slots deliberately left unfilled: nobody else cleared the bar.")
        int spareCapacity,
        List<CallCandidateDto> calls,
        @Schema(description = "Below the bar, shown so the cut-off is visible rather than hidden.")
        List<CallCandidateDto> nextInLine,
        NotCalledSummaryDto notCalled) {
}
