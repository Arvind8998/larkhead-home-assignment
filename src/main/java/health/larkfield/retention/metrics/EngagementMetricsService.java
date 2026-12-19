package health.larkfield.retention.metrics;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.ReasonCode;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.engagement.EngagementSnapshotService;
import health.larkfield.retention.scoring.MorningListService;
import health.larkfield.retention.scoring.ScoredMember;
import health.larkfield.retention.web.dto.ClientEngagementDto;
import health.larkfield.retention.web.dto.CoachSummaryDto;
import health.larkfield.retention.web.dto.DayOverviewDto;
import health.larkfield.retention.web.dto.MeasurementSummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The numbers the people in the brief will ask about.
 *
 * <p>The account manager's concern is concrete: employer clients see a monthly engagement
 * report and renewals hang on it. Any change to how members are contacted has to be
 * visible per client, early, rather than discovered when a report goes out.
 */
@Service
@RequiredArgsConstructor
public class EngagementMetricsService {

    private final EngagementSnapshotService snapshotService;
    private final MorningListService morningListService;
    private final LarkfieldProperties properties;

    public List<ClientEngagementDto> byClient(LocalDate date) {
        List<EngagementSnapshot> snapshots = snapshotService.buildFor(date);
        Map<String, List<EngagementSnapshot>> grouped = snapshots.stream()
                .collect(Collectors.groupingBy(EngagementSnapshot::clientId));

        return grouped.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    List<EngagementSnapshot> members = entry.getValue();
                    long total = members.size();
                    long engaged7 = members.stream().filter(s -> s.activeDaysLast7() > 0).count();
                    long engaged14 = members.stream().filter(s -> s.activeDaysLast14() > 0).count();
                    return ClientEngagementDto.builder()
                            .clientId(entry.getKey())
                            .clientName(members.getFirst().clientName())
                            .activeMembers(total)
                            .engagedLast7Days(engaged7)
                            .engagementRateLast7Days(rate(engaged7, total))
                            .engagedLast14Days(engaged14)
                            .engagementRateLast14Days(rate(engaged14, total))
                            .atRisk(members.stream()
                                    .filter(s -> s.effectiveSilenceDays() >= 2
                                            && s.effectiveSilenceDays() <= 6)
                                    .count())
                            .inMeasurementHoldout(members.stream()
                                    .filter(EngagementSnapshot::heldOut).count())
                            .build();
                })
                .toList();
    }

    public MeasurementSummaryDto measurement(LocalDate date) {
        List<EngagementSnapshot> snapshots = snapshotService.buildFor(date);
        List<EngagementSnapshot> holdout = snapshots.stream()
                .filter(EngagementSnapshot::heldOut).toList();
        List<EngagementSnapshot> treatment = snapshots.stream()
                .filter(s -> !s.heldOut()).toList();

        return MeasurementSummaryDto.builder()
                .date(date)
                .holdoutPercent(properties.getMeasurement().getHoldoutPercent())
                .holdoutScope(properties.getMeasurement().getHoldoutScope().name())
                .membersInHoldout(holdout.size())
                .membersInTreatment(treatment.size())
                .holdoutEngagementRateLast7Days(engagementRate(holdout))
                .treatmentEngagementRateLast7Days(engagementRate(treatment))
                .note("""
                        The two rates should look the same today — nothing has been withheld \
                        yet, so a gap here would mean the split is not random. The comparison \
                        becomes meaningful after six weeks of running the engine. Report \
                        client engagement on the treatment group only, or the holdout will \
                        show up as a drop that nobody intended.""")
                .build();
    }

    public DayOverviewDto overview(LocalDate date) {
        MorningListService.DayAssessment assessment = morningListService.assess(date);
        List<ScoredMember> all = assessment.allScored();

        Map<String, Long> byReason = all.stream()
                .filter(s -> assessment.calledMemberIds().contains(s.memberId()))
                .collect(Collectors.groupingBy(s -> s.primaryReason().name(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));

        int coaches = assessment.lists().size();
        int capacity = properties.getScoring().getDailyCallCapacity();

        return DayOverviewDto.builder()
                .date(date)
                .activeMembers(all.size())
                .coaches(coaches)
                .callCapacityPerCoach(capacity)
                .totalCallCapacity(coaches * capacity)
                .callsScheduled(assessment.calledMemberIds().size())
                .inRecoverableWindow(all.stream()
                        .map(ScoredMember::snapshot)
                        .filter(s -> !s.neverActivated())
                        .filter(s -> s.daysSinceLastActivity() >= 3 && s.daysSinceLastActivity() <= 5)
                        .count())
                .beyondRecovery(all.stream()
                        .map(ScoredMember::snapshot)
                        .filter(s -> s.effectiveSilenceDays() > 13)
                        .count())
                .steady(all.stream()
                        .map(ScoredMember::snapshot)
                        .filter(s -> !s.neverActivated() && s.daysSinceLastActivity() <= 1)
                        .count())
                .neverActivated(all.stream()
                        .map(ScoredMember::snapshot)
                        .filter(EngagementSnapshot::neverActivated).count())
                .withoutTimezone(all.stream()
                        .map(ScoredMember::snapshot)
                        .filter(s -> !s.hasKnownTimezone()).count())
                .callsByReason(byReason)
                .build();
    }

    /** Coaches with the most urgent work first, so the picker is useful rather than alphabetical. */
    public List<CoachSummaryDto> coachSummaries(LocalDate date) {
        MorningListService.DayAssessment assessment = morningListService.assess(date);
        Comparator<CoachSummaryDto> mostUrgentFirst =
                Comparator.comparingLong(CoachSummaryDto::urgentCount).reversed()
                        .thenComparing(CoachSummaryDto::coachId);

        List<CoachSummaryDto> summaries = assessment.lists().values().stream()
                .map(list -> CoachSummaryDto.builder()
                        .coachId(list.coachId())
                        .caseloadSize(list.caseloadSize())
                        .callsToday(list.calls().size())
                        .atRiskNotCalled(list.countHandedToAutomation())
                        .urgentCount(list.calls().stream()
                                .filter(c -> c.primaryReason() == ReasonCode.AWAITING_COACH_REPLY
                                        || c.primaryReason() == ReasonCode.SILENT_IN_FRAGILE_WEEK
                                        || c.primaryReason() == ReasonCode.CLINICAL_CHECK_IN)
                                .count())
                        .build())
                .collect(Collectors.toCollection(java.util.ArrayList::new));

        summaries.sort(mostUrgentFirst);
        return List.copyOf(summaries);
    }

    private static double engagementRate(List<EngagementSnapshot> members) {
        long engaged = members.stream().filter(s -> s.activeDaysLast7() > 0).count();
        return rate(engaged, members.size());
    }

    private static double rate(long numerator, long denominator) {
        if (denominator == 0) {
            return 0.0d;
        }
        return Math.round((double) numerator / denominator * 10_000d) / 10_000d;
    }
}
