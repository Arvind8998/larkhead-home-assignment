package health.larkfield.retention.web.dto;

import health.larkfield.retention.domain.enums.Program;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;

@Builder
@Schema(description = "Who the member is, as much as a coach needs before dialling.")
public record MemberSummaryDto(
        String memberId,
        String clientId,
        String clientName,
        Program program,
        String programLabel,
        int tenureDays,
        Instant enrolledAt,
        String timezone,
        String deviceOs,
        Integer daysSinceLastActivity,
        Instant lastActivityAt,
        int activeDaysLast7,
        int activeDaysLast14,
        int trackingActionsLast7,
        int automatedTouchesLast14,
        Integer daysSinceCoachCall,
        boolean awaitingCoachReply,
        Integer daysAwaitingReply,
        boolean heldOut) {
}
