package health.larkfield.retention.scoring;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.enums.Program;
import health.larkfield.retention.domain.enums.ReasonCode;
import health.larkfield.retention.engagement.EngagementSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The ranking is the product, so these tests are written as the claims the list makes to a
 * coach rather than as coverage of methods.
 */
class RulesRetentionScorerTest {

    private static final Instant NOW = Instant.parse("2026-11-30T00:00:00Z");

    private RulesRetentionScorer scorer;

    @BeforeEach
    void setUp() {
        LarkfieldProperties properties = new LarkfieldProperties();
        scorer = new RulesRetentionScorer(
                properties, new ReturnProbabilityTable(), new ReachabilityCurve(), new OpenerComposer());
    }

    @Nested
    @DisplayName("Ranking by what a call can save, not by how disengaged someone is")
    class Ranking {

        @Test
        @DisplayName("A member quiet four days outranks one quiet three weeks")
        void recoverableBeatsLost() {
            ScoredMember recoverable = scorer.score(member().daysSilent(4).tenureDays(10).build());
            ScoredMember lost = scorer.score(member().daysSilent(21).tenureDays(27).build());

            assertThat(lost.lapseRisk())
                    .as("the long-gone member is unambiguously the higher risk")
                    .isGreaterThan(recoverable.lapseRisk());
            assertThat(recoverable.score())
                    .as("but the call that can still land is the one worth making")
                    .isGreaterThan(lost.score());
        }

        @Test
        @DisplayName("A member silent beyond the horizon scores nothing at all")
        void pastRecoveryScoresZero() {
            assertThat(scorer.score(member().daysSilent(20).tenureDays(40).build()).score())
                    .isZero();
        }

        @Test
        @DisplayName("An active, established member is not worth a call")
        void steadyMemberIsNotCalled() {
            ScoredMember steady = scorer.score(member().daysSilent(0).tenureDays(45).build());
            assertThat(steady.score())
                    .isLessThan(new LarkfieldProperties().getScoring().getMinimumScoreToCall());
        }

        @Test
        @DisplayName("The same gap matters far more in the first week than in the second month")
        void firstWeekSilenceOutranksEstablishedSilence() {
            ScoredMember newMember = scorer.score(member().daysSilent(3).tenureDays(5).build());
            ScoredMember established = scorer.score(member().daysSilent(3).tenureDays(45).build());

            assertThat(newMember.score()).isGreaterThan(established.score() * 5);
            assertThat(newMember.primaryReason()).isEqualTo(ReasonCode.SILENT_IN_FRAGILE_WEEK);
        }
    }

    @Nested
    @DisplayName("Reasons a coach needs before dialling")
    class Reasons {

        @Test
        @DisplayName("An unanswered message outranks everything: that one is our fault")
        void unansweredMessageTakesPriority() {
            ScoredMember scored = scorer.score(member()
                    .daysSilent(1)
                    .tenureDays(30)
                    .awaitingCoachReply(true)
                    .daysAwaitingReply(2)
                    .build());

            assertThat(scored.primaryReason()).isEqualTo(ReasonCode.AWAITING_COACH_REPLY);
            assertThat(scored.score()).isGreaterThan(0.4);
            assertThat(scored.suggestedOpener()).containsIgnoringCase("sorry");
        }

        @Test
        @DisplayName("A stale unanswered message no longer jumps the queue")
        void staleUnansweredMessageExpires() {
            ScoredMember stale = scorer.score(member()
                    .daysSilent(1).tenureDays(30)
                    .awaitingCoachReply(true).daysAwaitingReply(40)
                    .build());

            assertThat(stale.primaryReason()).isNotEqualTo(ReasonCode.AWAITING_COACH_REPLY);
        }

        @Test
        @DisplayName("Never-activated members are called, but not within hours of signing up")
        void neverActivated() {
            assertThat(scorer.score(member().daysSilent(null).tenureDays(3).build()))
                    .satisfies(s -> {
                        assertThat(s.primaryReason()).isEqualTo(ReasonCode.NEVER_ACTIVATED);
                        assertThat(s.score()).isGreaterThan(0.5);
                    });

            assertThat(scorer.score(member().daysSilent(null).tenureDays(0).build()).score())
                    .as("enrolled today and not yet opened the app is not a problem")
                    .isZero();
        }

        @Test
        @DisplayName("A member with no timezone is raised for a human, because no message can reach them")
        void noTimezoneIsRaisedForAHuman() {
            ScoredMember withZone = scorer.score(member().daysSilent(4).tenureDays(20).build());
            ScoredMember withoutZone = scorer.score(
                    member().daysSilent(4).tenureDays(20).timezone(null).build());

            assertThat(withoutZone.score()).isGreaterThan(withZone.score());
            assertThat(withoutZone.primaryReason()).isEqualTo(ReasonCode.UNREACHABLE_BY_AUTOMATION);
        }

        @Test
        @DisplayName("Members automation has already failed on are escalated, not nudged again")
        void automationExhausted() {
            ScoredMember scored = scorer.score(member()
                    .daysSilent(4).tenureDays(20).automatedTouchesLast14(7).build());

            assertThat(scored.primaryReason()).isEqualTo(ReasonCode.AUTOMATION_EXHAUSTED);
            assertThat(scored.suggestedOpener()).containsIgnoringCase("do not repeat the nudge");
        }

        @Test
        @DisplayName("Someone called yesterday drops down the list rather than being called again")
        void recentCallCoolsDown() {
            ScoredMember fresh = scorer.score(member().daysSilent(4).tenureDays(10).build());
            ScoredMember justCalled = scorer.score(
                    member().daysSilent(4).tenureDays(10).daysSinceCoachCall(1).build());

            assertThat(justCalled.score()).isLessThan(fresh.score());
        }
    }

    @Nested
    @DisplayName("GLP-1 members are handled clinically")
    class Clinical {

        @Test
        @DisplayName("The opener asks about the medication before it asks about logging")
        void openerLeadsWithMedication() {
            ScoredMember scored = scorer.score(
                    member().program(Program.GLP1).daysSilent(5).tenureDays(12).build());

            assertThat(scored.clinicalHandling()).isTrue();
            assertThat(scored.primaryReason()).isEqualTo(ReasonCode.CLINICAL_CHECK_IN);
            assertThat(scored.suggestedOpener())
                    .containsIgnoringCase("medication")
                    .containsIgnoringCase("side effects");

            int medication = scored.suggestedOpener().toLowerCase().indexOf("medication");
            int logging = scored.suggestedOpener().toLowerCase().indexOf("logged");
            assertThat(medication).isLessThan(logging);
        }

        @Test
        @DisplayName("A quiet GLP-1 member in week one is sent to the clinical team, not coached through it")
        void earlyGlp1SilenceIsClinical() {
            ScoredMember scored = scorer.score(
                    member().program(Program.GLP1).daysSilent(3).tenureDays(5).build());

            assertThat(scored.suggestedOpener()).containsIgnoringCase("clinical team");
        }

        @Test
        @DisplayName("An unanswered message still comes first, even on GLP-1")
        void apologyStillWins() {
            ScoredMember scored = scorer.score(member()
                    .program(Program.GLP1).daysSilent(5).tenureDays(12)
                    .awaitingCoachReply(true).daysAwaitingReply(1)
                    .build());

            assertThat(scored.suggestedOpener()).containsIgnoringCase("sorry");
        }
    }

    @Nested
    @DisplayName("Every row can be argued with")
    class Explainability {

        @Test
        @DisplayName("Each score carries the factors that produced it")
        void factorsArePresent() {
            ScoredMember scored = scorer.score(member()
                    .program(Program.GLP1).daysSilent(4).tenureDays(6)
                    .automatedTouchesLast14(6).build());

            assertThat(scored.factors()).hasSizeGreaterThanOrEqualTo(4);
            assertThat(scored.factors()).extracting(ScoredMember.ScoreFactor::label)
                    .contains("Risk of lapsing", "Still reachable", "First-week cliff",
                            "GLP-1 programme", "Automation has not worked");
            assertThat(scored.factors()).allSatisfy(
                    f -> assertThat(f.detail()).isNotBlank());
        }

        @Test
        @DisplayName("The window countdown reaches zero once self-return has collapsed")
        void windowCountdown() {
            assertThat(scorer.score(member().daysSilent(3).tenureDays(10).build())
                    .daysLeftInWindow()).isEqualTo(3);
            assertThat(scorer.score(member().daysSilent(8).tenureDays(10).build())
                    .daysLeftInWindow()).isZero();
        }
    }

    // ------------------------------------------------------------------ fixtures

    private static SnapshotBuilder member() {
        return new SnapshotBuilder();
    }

    /** Small builder so each test states only the one thing it is about. */
    private static final class SnapshotBuilder {
        private Program program = Program.WEIGHT;
        private Integer daysSilent = 0;
        private int tenureDays = 20;
        private String timezone = "America/New_York";
        private boolean awaitingCoachReply;
        private Integer daysAwaitingReply;
        private int automatedTouchesLast14;
        private Integer daysSinceCoachCall;

        SnapshotBuilder program(Program value) {
            this.program = value;
            return this;
        }

        SnapshotBuilder daysSilent(Integer value) {
            this.daysSilent = value;
            return this;
        }

        SnapshotBuilder tenureDays(int value) {
            this.tenureDays = value;
            return this;
        }

        SnapshotBuilder timezone(String value) {
            this.timezone = value;
            return this;
        }

        SnapshotBuilder awaitingCoachReply(boolean value) {
            this.awaitingCoachReply = value;
            return this;
        }

        SnapshotBuilder daysAwaitingReply(Integer value) {
            this.daysAwaitingReply = value;
            return this;
        }

        SnapshotBuilder automatedTouchesLast14(int value) {
            this.automatedTouchesLast14 = value;
            return this;
        }

        SnapshotBuilder daysSinceCoachCall(Integer value) {
            this.daysSinceCoachCall = value;
            return this;
        }

        EngagementSnapshot build() {
            return EngagementSnapshot.builder()
                    .memberId("M00001")
                    .clientId("C01")
                    .clientName("Harbor County Schools")
                    .program(program)
                    .status(MemberStatus.ACTIVE)
                    .enrolledAt(NOW.minus(tenureDays, ChronoUnit.DAYS))
                    .timezone(timezone)
                    .deviceOs("ios")
                    .coachId("CO001")
                    .tenureDays(tenureDays)
                    .daysSinceLastActivity(daysSilent)
                    .lastActivityAt(daysSilent == null ? null : NOW.minus(daysSilent, ChronoUnit.DAYS))
                    .activeDaysLast7(daysSilent == null ? 0 : Math.max(0, 7 - daysSilent))
                    .activeDaysLast14(daysSilent == null ? 0 : Math.max(0, 14 - daysSilent))
                    .eventsLast7(0)
                    .trackingActionsLast7(0)
                    .activeDaysFirstThreeDays(0)
                    .awaitingCoachReply(awaitingCoachReply)
                    .daysAwaitingReply(daysAwaitingReply)
                    .lastInboundMessageAt(null)
                    .lastCoachCallAt(null)
                    .daysSinceCoachCall(daysSinceCoachCall)
                    .automatedTouchesLast14(automatedTouchesLast14)
                    .lastAutomatedTouchAt(null)
                    .optedOutChannels(EnumSet.noneOf(Channel.class))
                    .heldOut(false)
                    .build();
        }
    }
}
