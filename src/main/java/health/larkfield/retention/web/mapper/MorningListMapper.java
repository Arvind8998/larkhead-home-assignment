package health.larkfield.retention.web.mapper;

import health.larkfield.retention.scoring.MorningListService;
import health.larkfield.retention.scoring.ScoredMember;
import health.larkfield.retention.web.dto.CallCandidateDto;
import health.larkfield.retention.web.dto.MorningListResponse;
import health.larkfield.retention.web.dto.NotCalledSummaryDto;
import health.larkfield.retention.web.dto.ScoreFactorDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;
import java.util.stream.IntStream;

@Mapper(componentModel = "spring", uses = MemberMapper.class)
public interface MorningListMapper {

    @Mapping(target = "rank", ignore = true)
    @Mapping(target = "member", source = "snapshot")
    @Mapping(target = "reasonCode", source = "primaryReason")
    CallCandidateDto toCandidate(ScoredMember scored);

    ScoreFactorDto toFactorDto(ScoredMember.ScoreFactor factor);

    List<ScoreFactorDto> toFactorDtos(List<ScoredMember.ScoreFactor> factors);

    /** Ranks are positional, so they are applied after mapping rather than carried on the model. */
    default List<CallCandidateDto> toRankedCandidates(List<ScoredMember> scored) {
        List<CallCandidateDto> mapped = scored.stream().map(this::toCandidate).toList();
        return IntStream.range(0, mapped.size())
                .mapToObj(i -> withRank(mapped.get(i), i + 1))
                .toList();
    }

    default CallCandidateDto withRank(CallCandidateDto dto, int rank) {
        return CallCandidateDto.builder()
                .rank(rank)
                .member(dto.member())
                .score(dto.score())
                .lapseRisk(dto.lapseRisk())
                .reachability(dto.reachability())
                .reasonCode(dto.reasonCode())
                .reasonHeadline(dto.reasonHeadline())
                .reasonDetail(dto.reasonDetail())
                .daysLeftInWindow(dto.daysLeftInWindow())
                .clinicalHandling(dto.clinicalHandling())
                .suggestedOpener(dto.suggestedOpener())
                .factors(dto.factors())
                .build();
    }

    default MorningListResponse toResponse(MorningListService.CoachList list) {
        return MorningListResponse.builder()
                .coachId(list.coachId())
                .date(list.date())
                .callCapacity(list.capacity())
                .caseloadSize(list.caseloadSize())
                .callThreshold(list.threshold())
                .spareCapacity(list.spareCapacity())
                .calls(toRankedCandidates(list.calls()))
                .nextInLine(rankFrom(list.nextInLine(), list.calls().size()))
                .notCalled(NotCalledSummaryDto.builder()
                        .steady(list.countSteady())
                        .atRiskHandedToAutomation(list.countHandedToAutomation())
                        .beyondRecovery(list.countBeyondRecovery())
                        .inMeasurementHoldout(list.countHeldOut())
                        .build())
                .build();
    }

    private List<CallCandidateDto> rankFrom(List<ScoredMember> scored, int offset) {
        List<CallCandidateDto> mapped = scored.stream().map(this::toCandidate).toList();
        return IntStream.range(0, mapped.size())
                .mapToObj(i -> withRank(mapped.get(i), offset + i + 1))
                .toList();
    }
}
