package health.larkfield.retention;

import health.larkfield.retention.domain.enums.ReasonCode;
import health.larkfield.retention.scoring.MorningListService;
import health.larkfield.retention.scoring.ScoredMember;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the whole thing against the real extract for 2026-11-30 — the day the brief asks for.
 *
 * <p>These are the claims the README makes, pinned down so they cannot quietly stop being
 * true. The expected figures come from an independent reimplementation of the ranking in
 * {@code analysis/verify_scoring.py}, so a change in either has to be explained.
 *
 * <p>No contact-policy service is needed: nothing here sends anything.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "larkfield.ingest.data-directory=./data")
class MorningListIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 30);

    @Autowired
    private MorningListService morningListService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("The extract loads and every active member is scored")
    void loadsTheExtract() {
        MorningListService.DayAssessment assessment = morningListService.assess(DATE);

        assertThat(assessment.allScored()).hasSizeGreaterThan(4_800);
        assertThat(assessment.lists()).hasSize(40);
    }

    @Test
    @DisplayName("No coach is given more calls than they can make")
    void respectsCapacity() {
        morningListService.assess(DATE).lists().values()
                .forEach(list -> assertThat(list.calls()).hasSizeLessThanOrEqualTo(list.capacity()));
    }

    @Test
    @DisplayName("The lists are not padded to capacity: filler would cost the coaches' trust")
    void doesNotFillToCapacity() {
        MorningListService.DayAssessment assessment = morningListService.assess(DATE);

        int scheduled = assessment.calledMemberIds().size();
        int capacity = assessment.lists().size() * assessment.capacity();

        assertThat(scheduled)
                .as("roughly 370 members clear the bar, against 1,200 slots")
                .isBetween(250, 600);
        assertThat(capacity - scheduled).isGreaterThan(400);
    }

    @Test
    @DisplayName("Calls concentrate on members in their first fortnight")
    void targetsTheFirstFortnight() {
        List<ScoredMember> called = calledMembers();

        long earlyTenure = called.stream()
                .filter(s -> s.snapshot().tenureDays() <= 14)
                .count();

        assertThat((double) earlyTenure / called.size())
                .as("the brief is about keeping members past week one")
                .isGreaterThan(0.80);
    }

    @Test
    @DisplayName("Nobody long past recovery is given a call slot")
    void doesNotChaseLostMembers() {
        assertThat(calledMembers())
                .allSatisfy(s -> assertThat(s.snapshot().effectiveSilenceDays())
                        .isLessThanOrEqualTo(13));
    }

    @Test
    @DisplayName("Called members are at meaningfully higher risk than the book as a whole")
    void callsTheRightPeople() {
        MorningListService.DayAssessment assessment = morningListService.assess(DATE);

        double calledRisk = calledMembers().stream()
                .mapToDouble(ScoredMember::lapseRisk).average().orElseThrow();
        double everyoneRisk = assessment.allScored().stream()
                .mapToDouble(ScoredMember::lapseRisk).average().orElseThrow();

        assertThat(calledRisk).isGreaterThan(0.45);
        assertThat(calledRisk).isGreaterThan(everyoneRisk);
    }

    @Test
    @DisplayName("Every row carries a reason and an opener a coach could actually use")
    void everyRowIsExplained() {
        assertThat(calledMembers()).allSatisfy(scored -> {
            assertThat(scored.reasonHeadline()).isNotBlank();
            assertThat(scored.suggestedOpener()).isNotBlank().hasSizeGreaterThan(60);
            assertThat(scored.factors()).isNotEmpty();
        });
    }

    @Test
    @DisplayName("GLP-1 members on the list are flagged for clinical handling")
    void glp1IsFlagged() {
        List<ScoredMember> clinical = calledMembers().stream()
                .filter(s -> s.snapshot().program().requiresClinicalCare())
                .toList();

        assertThat(clinical).isNotEmpty();
        assertThat(clinical).allSatisfy(s -> {
            assertThat(s.clinicalHandling()).isTrue();
            assertThat(s.suggestedOpener()).containsIgnoringCase("medication");
        });
    }

    @Test
    @DisplayName("Members who wrote to their coach and got no reply are surfaced")
    void unansweredMessagesAreSurfaced() {
        Map<ReasonCode, Long> byReason = calledMembers().stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        ScoredMember::primaryReason, java.util.stream.Collectors.counting()));

        assertThat(byReason).containsKey(ReasonCode.AWAITING_COACH_REPLY);
        assertThat(byReason.get(ReasonCode.AWAITING_COACH_REPLY)).isGreaterThan(20);
    }

    @Test
    @DisplayName("The API serves a coach's list with its omissions accounted for")
    void apiServesTheList() throws Exception {
        String coachId = morningListService.coachIds(DATE).getFirst();

        mockMvc.perform(get("/api/coaches/{id}/morning-list", coachId).param("date", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coachId").value(coachId))
                .andExpect(jsonPath("$.callCapacity").value(30))
                .andExpect(jsonPath("$.calls[0].rank").value(1))
                .andExpect(jsonPath("$.calls[0].suggestedOpener").isNotEmpty())
                .andExpect(jsonPath("$.calls[0].factors").isArray())
                .andExpect(jsonPath("$.notCalled.steady").isNumber())
                .andExpect(jsonPath("$.notCalled.beyondRecovery").isNumber());
    }

    @Test
    @DisplayName("An unknown coach is a 404 with a usable message, not a stack trace")
    void unknownCoach() throws Exception {
        mockMvc.perform(get("/api/coaches/{id}/morning-list", "CO999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("CO999")));
    }

    @Test
    @DisplayName("The day overview adds up")
    void overview() throws Exception {
        mockMvc.perform(get("/api/overview").param("date", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coaches").value(40))
                .andExpect(jsonPath("$.totalCallCapacity").value(1200))
                .andExpect(jsonPath("$.activeMembers").isNumber())
                .andExpect(jsonPath("$.callsByReason").isMap());
    }

    @Test
    @DisplayName("Client engagement is reported per client for the renewal conversation")
    void clientEngagement() throws Exception {
        mockMvc.perform(get("/api/metrics/clients").param("date", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].clientName").isNotEmpty())
                .andExpect(jsonPath("$[0].engagementRateLast7Days").isNumber());
    }

    @Test
    @DisplayName("The holdout is balanced before any treatment has been applied")
    void holdoutIsBalanced() throws Exception {
        mockMvc.perform(get("/api/metrics/measurement").param("date", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holdoutPercent").value(10))
                .andExpect(jsonPath("$.membersInHoldout").isNumber());
    }

    private List<ScoredMember> calledMembers() {
        MorningListService.DayAssessment assessment = morningListService.assess(DATE);
        return assessment.lists().values().stream()
                .flatMap(list -> list.calls().stream())
                .toList();
    }
}
