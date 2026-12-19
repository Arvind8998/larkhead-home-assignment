package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Builder
@Schema(description = "One execution of the automated outreach path.")
public record OutreachRunResponse(
        Long id,
        LocalDate targetDate,
        Instant startedAt,
        Instant finishedAt,
        boolean dryRun,
        int candidatesConsidered,
        int plansMade,
        @Schema(description = "Count by outcome: SENT, BLOCKED_BY_POLICY, SUPPRESSED_BY_ENGINE, HELD_OUT, POLICY_UNAVAILABLE, PLANNED.")
        Map<String, Long> outcomeCounts,
        @Schema(description = "Why messages were not cleared: the service's own block reasons, plus ours when it gave no answer.")
        Map<String, Long> policyBlockReasons,
        @Schema(description = "Why we decided not to ask at all.")
        Map<String, Long> engineSuppressionReasons,
        Map<String, Long> channelCounts,
        Map<String, Long> templateCounts,
        List<OutreachAttemptDto> attempts) {
}
