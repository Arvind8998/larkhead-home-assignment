package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
@Schema(description = "A single member, with enough recent history to make sense of the score.")
public record MemberDetailResponse(
        MemberSummaryDto member,
        String coachId,
        CallCandidateDto assessment,
        List<TimelineEntryDto> recentActivity) {

    @Builder
    @Schema(description = "One thing that happened, from any of the three event sources.")
    public record TimelineEntryDto(Instant at, String kind, String detail) {
    }
}
