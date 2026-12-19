package health.larkfield.retention.scoring;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.engagement.EngagementSnapshotService;
import health.larkfield.retention.measurement.HoldoutAssigner;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds each coach's list for a day, and — just as importantly — says who was left off it.
 *
 * <p>Two rules give the list its shape. It never exceeds what a coach can actually do, and
 * it does not fill to capacity for the sake of it: a member has to clear a bar to earn a
 * call. On the extract provided, that means around ten calls a coach rather than thirty,
 * because most long-tenured members who go quiet for a few days come back on their own and a
 * call to them is a call not made to someone in their first fortnight.
 *
 * <p>Everyone left off is accounted for. A list whose omissions are invisible is a list a
 * coach has to second-guess, and a coach who second-guesses it goes back to the dashboards.
 */
@Service
@RequiredArgsConstructor
public class MorningListService {

    private final EngagementSnapshotService snapshotService;
    private final RetentionScorer scorer;
    private final LarkfieldProperties properties;
    private final HoldoutAssigner holdoutAssigner;

    /** Scores the whole population once; callers slice it by coach. */
    public DayAssessment assess(LocalDate date) {
        return assess(date, snapshotService.buildFor(date));
    }

    /**
     * Scores snapshots the caller has already built.
     *
     * <p>Building the snapshots is the expensive half of a day: several aggregate queries over
     * a couple of hundred thousand events. The outreach run needs both the snapshots and the
     * call lists, and before this overload existed it built them twice — which is most of why
     * a run took ninety seconds.
     */
    public DayAssessment assess(LocalDate date, List<EngagementSnapshot> snapshots) {
        LarkfieldProperties.Scoring config = properties.getScoring();

        List<ScoredMember> scored = snapshots.stream()
                .map(scorer::score)
                .toList();

        Map<String, List<ScoredMember>> byCoach = scored.stream()
                .filter(s -> s.coachId() != null)
                .collect(Collectors.groupingBy(ScoredMember::coachId));

        boolean holdoutCoversCalls = holdoutAssigner.holdoutAppliesToCalls();

        Map<String, CoachList> lists = new LinkedHashMap<>();
        byCoach.keySet().stream().sorted().forEach(coachId -> {
            List<ScoredMember> ranked = byCoach.get(coachId).stream()
                    .filter(s -> !(holdoutCoversCalls && s.snapshot().heldOut()))
                    .filter(s -> s.score() > 0)
                    .sorted(Comparator.comparingDouble(ScoredMember::score).reversed()
                            .thenComparing(ScoredMember::memberId))
                    .toList();

            List<ScoredMember> calls = ranked.stream()
                    .filter(s -> s.score() >= config.getMinimumScoreToCall())
                    .limit(config.getDailyCallCapacity())
                    .toList();

            List<ScoredMember> nextInLine = ranked.stream()
                    .skip(calls.size())
                    .limit(Math.min(config.getNextInLineToShow(),
                            Math.max(0, config.getDailyCallCapacity() - calls.size())))
                    .toList();

            lists.put(coachId, CoachList.builder()
                    .coachId(coachId)
                    .date(date)
                    .calls(calls)
                    .nextInLine(nextInLine)
                    .caseload(byCoach.get(coachId))
                    .capacity(config.getDailyCallCapacity())
                    .threshold(config.getMinimumScoreToCall())
                    .build());
        });

        return new DayAssessment(date, scored, lists, config.getDailyCallCapacity());
    }

    public Optional<CoachList> forCoach(LocalDate date, String coachId) {
        return Optional.ofNullable(assess(date).lists().get(coachId));
    }

    public List<String> coachIds(LocalDate date) {
        return assess(date).lists().keySet().stream().sorted().toList();
    }

    /** The whole day, scored once, so coach lists and outreach agree on who was called. */
    public record DayAssessment(LocalDate date,
                                List<ScoredMember> allScored,
                                Map<String, CoachList> lists,
                                int capacity) {

        /** Members a coach is being asked to call today. Outreach must not double up. */
        public Set<String> calledMemberIds() {
            return lists.values().stream()
                    .flatMap(l -> l.calls().stream())
                    .map(ScoredMember::memberId)
                    .collect(Collectors.toSet());
        }
    }

    @Builder
    public record CoachList(String coachId,
                            LocalDate date,
                            List<ScoredMember> calls,
                            /** Below the bar, shown only so the cut-off is visible. */
                            List<ScoredMember> nextInLine,
                            List<ScoredMember> caseload,
                            int capacity,
                            double threshold) {

        public int caseloadSize() {
            return caseload.size();
        }

        /** Call slots the engine deliberately did not fill. */
        public int spareCapacity() {
            return Math.max(0, capacity - calls.size());
        }

        public long countHandedToAutomation() {
            return caseload.stream()
                    .filter(s -> !s.snapshot().heldOut())
                    .filter(s -> s.score() > 0 && s.score() < threshold)
                    .filter(s -> s.snapshot().effectiveSilenceDays() >= 2
                            && s.snapshot().effectiveSilenceDays() <= 13)
                    .count();
        }

        public long countBeyondRecovery() {
            return caseload.stream()
                    .filter(s -> s.snapshot().effectiveSilenceDays() > 13)
                    .count();
        }

        public long countHeldOut() {
            return caseload.stream().filter(s -> s.snapshot().heldOut()).count();
        }

        public long countSteady() {
            Set<String> called = calls.stream().map(ScoredMember::memberId).collect(Collectors.toSet());
            return caseload.stream()
                    .filter(s -> !called.contains(s.memberId()))
                    .map(ScoredMember::snapshot)
                    .filter(s -> !s.neverActivated() && s.daysSinceLastActivity() <= 1)
                    .count();
        }
    }
}
