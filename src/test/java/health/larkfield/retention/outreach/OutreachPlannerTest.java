package health.larkfield.retention.outreach;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.enums.Program;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.repository.OutreachAttemptRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutreachPlannerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 30);

    private OutreachPlanner planner;

    @BeforeEach
    void setUp() {
        OutreachAttemptRepository attempts = mock(OutreachAttemptRepository.class);
        when(attempts.findMembersSentSince(any())).thenReturn(List.of());
        planner = new OutreachPlanner(new LarkfieldProperties(), new ChannelSelector(), attempts);
    }

    private Optional<OutreachPlan> planFor(EngagementSnapshot snapshot) {
        return planFor(snapshot, Set.of());
    }

    private Optional<OutreachPlan> planFor(EngagementSnapshot snapshot, Set<String> called) {
        return planner.plan(List.of(snapshot), called, DATE).stream().findFirst();
    }

    @Test
    @DisplayName("A member a coach is calling today is not also texted")
    void noDoubleContact() {
        assertThat(planFor(member().daysSilent(4).build(), Set.of("M00001"))).isEmpty();
    }

    @Test
    @DisplayName("A member who is still active is left alone")
    void activeMembersAreNotNudged() {
        assertThat(planFor(member().daysSilent(0).build())).isEmpty();
        assertThat(planFor(member().daysSilent(1).build())).isEmpty();
    }

    @Test
    @DisplayName("A member slipping a few days gets a nudge")
    void slippingMemberIsNudged() {
        OutreachPlan plan = planFor(member().daysSilent(3).build()).orElseThrow();

        assertThat(plan.readyToCheck()).isTrue();
        assertThat(plan.template().category()).isEqualTo(MessageCategory.ENGAGEMENT);
    }

    @Test
    @DisplayName("Past a fortnight of silence we stop: messaging buys opt-outs, not returns")
    void beyondRecoveryIsSuppressed() {
        OutreachPlan plan = planFor(member().daysSilent(20).build()).orElseThrow();

        assertThat(plan.readyToCheck()).isFalse();
        assertThat(plan.suppressedAs()).isEqualTo(OutreachOutcome.SUPPRESSED_BY_ENGINE);
        assertThat(plan.suppressionReason()).contains("beyond the point");
    }

    @Test
    @DisplayName("Members with no timezone are skipped rather than sent to a certain block")
    void noTimezoneIsSuppressedBeforeAsking() {
        OutreachPlan plan = planFor(member().daysSilent(4).timezone(null).build()).orElseThrow();

        assertThat(plan.readyToCheck()).isFalse();
        assertThat(plan.suppressionReason()).contains("No timezone");
    }

    @Test
    @DisplayName("Members in the holdout are recorded as held out, not quietly dropped")
    void holdoutIsRecorded() {
        OutreachPlan plan = planFor(member().daysSilent(4).heldOut(true).build()).orElseThrow();

        assertThat(plan.suppressedAs()).isEqualTo(OutreachOutcome.HELD_OUT);
    }

    @Test
    @DisplayName("Opting out of every channel ends the matter")
    void fullyOptedOut() {
        OutreachPlan plan = planFor(member()
                .daysSilent(4)
                .optedOut(EnumSet.of(Channel.PUSH, Channel.IN_APP, Channel.EMAIL, Channel.SMS))
                .build()).orElseThrow();

        assertThat(plan.readyToCheck()).isFalse();
        assertThat(plan.suppressionReason()).contains("Opted out of every");
    }

    @Test
    @DisplayName("One channel is chosen up front; SMS is the last resort")
    void channelPreference() {
        assertThat(planFor(member().daysSilent(3).build()).orElseThrow().channel())
                .isEqualTo(Channel.PUSH);

        assertThat(planFor(member().daysSilent(3)
                .optedOut(EnumSet.of(Channel.PUSH, Channel.IN_APP, Channel.EMAIL)).build())
                .orElseThrow().channel())
                .isEqualTo(Channel.SMS);
    }

    @Test
    @DisplayName("GLP-1 members never get meal or progress prompts")
    void glp1GetsAGentleTemplate() {
        OutreachPlan plan = planFor(
                member().program(Program.GLP1).daysSilent(4).tenureDays(20).build()).orElseThrow();

        assertThat(plan.template()).isEqualTo(OutreachTemplate.GENTLE_RECONNECT);
        assertThat(OutreachTemplate.MEAL_LOG_NUDGE.allowedFor(Program.GLP1)).isFalse();
    }

    @Test
    @DisplayName("Nothing this engine sends is marketing")
    void neverMarketing() {
        assertThat(OutreachTemplate.values())
                .allSatisfy(t -> assertThat(t.category()).isEqualTo(MessageCategory.ENGAGEMENT));
    }

    @Test
    @DisplayName("Messages are timed for mid-morning where the member actually is")
    void sendTimeAvoidsQuietHours() {
        OutreachPlan plan = planFor(
                member().daysSilent(3).timezone("Asia/Tokyo").build()).orElseThrow();

        ZonedDateTime local = plan.sendAt().atZone(ZoneId.of("Asia/Tokyo"));
        assertThat(local.getHour()).isEqualTo(9);
        assertThat(local.getHour()).isBetween(8, 20);   // the policy service's quiet hours
    }

    @Test
    @DisplayName("A member who never started gets an activation nudge, not a win-back")
    void neverActivatedGetsActivation() {
        OutreachPlan plan = planFor(
                member().daysSilent(null).tenureDays(3).build()).orElseThrow();

        assertThat(plan.template()).isEqualTo(OutreachTemplate.ACTIVATION_SETUP);
    }

    @Test
    @DisplayName("A member gone over a week gets the low-pressure win-back")
    void winback() {
        OutreachPlan plan = planFor(member().daysSilent(9).build()).orElseThrow();

        assertThat(plan.template()).isEqualTo(OutreachTemplate.WINBACK_NO_PRESSURE);
    }

    // ------------------------------------------------------------------ fixtures

    private static Builder member() {
        return new Builder();
    }

    private static final class Builder {
        private static final Instant NOW = Instant.parse("2026-11-30T00:00:00Z");
        private Program program = Program.WEIGHT;
        private Integer daysSilent = 0;
        private int tenureDays = 20;
        private String timezone = "America/New_York";
        private Set<Channel> optedOut = EnumSet.noneOf(Channel.class);
        private boolean heldOut;

        Builder program(Program v) {
            this.program = v;
            return this;
        }

        Builder daysSilent(Integer v) {
            this.daysSilent = v;
            return this;
        }

        Builder tenureDays(int v) {
            this.tenureDays = v;
            return this;
        }

        Builder timezone(String v) {
            this.timezone = v;
            return this;
        }

        Builder optedOut(Set<Channel> v) {
            this.optedOut = v;
            return this;
        }

        Builder heldOut(boolean v) {
            this.heldOut = v;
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
                    .activeDaysLast7(0)
                    .activeDaysLast14(0)
                    .eventsLast7(0)
                    .trackingActionsLast7(0)
                    .activeDaysFirstThreeDays(0)
                    .awaitingCoachReply(false)
                    .automatedTouchesLast14(0)
                    .optedOutChannels(optedOut)
                    .heldOut(heldOut)
                    .build();
        }
    }
}
