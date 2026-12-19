package health.larkfield.retention.web.dto;

import lombok.Builder;

@Builder
public record CoachSummaryDto(
        String coachId,
        int caseloadSize,
        int callsToday,
        long atRiskNotCalled,
        long urgentCount) {
}
