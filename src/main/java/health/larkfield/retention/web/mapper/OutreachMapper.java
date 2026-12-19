package health.larkfield.retention.web.mapper;

import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.model.OutreachAttemptEntity;
import health.larkfield.retention.domain.model.OutreachRunEntity;
import health.larkfield.retention.web.dto.OutreachAttemptDto;
import health.larkfield.retention.web.dto.OutreachRunResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring")
public interface OutreachMapper {

    @Mapping(target = "id", source = "id")
    OutreachAttemptDto toAttemptDto(OutreachAttemptEntity entity);

    List<OutreachAttemptDto> toAttemptDtos(List<OutreachAttemptEntity> entities);

    /**
     * The counts matter more than the rows. Operations needs to see at a glance how many
     * messages policy stopped and why, without reading five thousand records.
     */
    default OutreachRunResponse toRunResponse(OutreachRunEntity run, boolean includeAttempts) {
        List<OutreachAttemptEntity> attempts = run.getAttempts();
        return OutreachRunResponse.builder()
                .id(run.getId())
                .targetDate(run.getTargetDate())
                .startedAt(run.getStartedAt())
                .finishedAt(run.getFinishedAt())
                .dryRun(run.isDryRun())
                .candidatesConsidered(run.getCandidatesConsidered())
                .plansMade(attempts.size())
                .outcomeCounts(countBy(attempts, a -> a.getOutcome().name()))
                // Both halves of "policy did not clear this": the service said no, or it
                // never answered. Counting only the first hides an outage completely.
                .policyBlockReasons(countBy(
                        attempts.stream()
                                .filter(a -> a.getOutcome() == OutreachOutcome.BLOCKED_BY_POLICY
                                        || a.getOutcome() == OutreachOutcome.POLICY_UNAVAILABLE)
                                .toList(),
                        a -> Objects.requireNonNullElse(a.getPolicyReason(), "unspecified")))
                .engineSuppressionReasons(countBy(
                        attempts.stream()
                                .filter(a -> a.getOutcome() == OutreachOutcome.SUPPRESSED_BY_ENGINE
                                        || a.getOutcome() == OutreachOutcome.HELD_OUT)
                                .toList(),
                        a -> Objects.requireNonNullElse(a.getSuppressionReason(), "unspecified")))
                .channelCounts(countBy(
                        attempts.stream().filter(a -> a.getChannel() != null).toList(),
                        a -> a.getChannel().name()))
                .templateCounts(countBy(
                        attempts.stream().filter(a -> a.getTemplateId() != null).toList(),
                        OutreachAttemptEntity::getTemplateId))
                .attempts(includeAttempts ? toAttemptDtos(attempts) : List.of())
                .build();
    }

    private static Map<String, Long> countBy(List<OutreachAttemptEntity> attempts,
                                             Function<OutreachAttemptEntity, String> key) {
        return attempts.stream()
                .collect(Collectors.groupingBy(key, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));
    }
}
