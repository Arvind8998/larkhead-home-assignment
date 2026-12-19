package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.LocalDate;
import java.util.Map;

@Builder
@Schema(description = "How the whole book looks on one day, and how the calls are allocated.")
public record DayOverviewDto(
        LocalDate date,
        long activeMembers,
        int coaches,
        int callCapacityPerCoach,
        int totalCallCapacity,
        int callsScheduled,
        long inRecoverableWindow,
        long beyondRecovery,
        long steady,
        long neverActivated,
        long withoutTimezone,
        @Schema(description = "Members on the call lists, counted by primary reason.")
        Map<String, Long> callsByReason) {
}
