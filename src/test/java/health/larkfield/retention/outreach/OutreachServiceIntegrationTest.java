package health.larkfield.retention.outreach;

import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.model.OutreachAttemptEntity;
import health.larkfield.retention.policy.ContactPolicyClient;
import health.larkfield.retention.repository.OutreachAttemptRepository;
import health.larkfield.retention.scoring.MorningListService;
import health.larkfield.retention.web.dto.OutreachRunResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The outreach path against the real extract, as a dry run.
 *
 * <p>Dry run on purpose: a live run would call the contact-policy service, and that service
 * treats every allow as a message actually sent. A test suite is not entitled to consume
 * members' daily contact allowance, and CI cannot depend on another team's service being up.
 * The policy client's own behaviour — retries, circuit breaker, never retrying a 2xx — is
 * covered against a mock server in {@code ContactPolicyClientTest}.
 */
@SpringBootTest
@TestPropertySource(properties = "larkfield.ingest.data-directory=./data")
class OutreachServiceIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 30);

    @Autowired
    private OutreachService outreachService;

    @Autowired
    private MorningListService morningListService;

    @Autowired
    private OutreachAttemptRepository attemptRepository;

    /**
     * The real client, not a mock, read for its own call counter.
     *
     * <p>This asserts "never touches the policy service" rather than leaving it to the test's
     * name, which is what an earlier version of this did. It matters: the stub treats every
     * allow as a message sent and counts it against the member's 24-hour frequency limit, so a
     * dry run that reached the service would silently spend the allowance of every member it
     * planned for, and the live run afterwards would be blocked for all of them.
     *
     * <p>A mocked bean would have been the obvious way to assert it and is the wrong one here.
     * Mockito's inline mock maker instruments bytecode through Byte Buddy, and the version
     * Spring Boot 3.4.1 pins supports Java 24, so on a Java 25 toolchain creating the mock
     * fails and the whole application context fails to load. {@code checksMade()} is the
     * counter the production code itself increments on every attempt, inside the retry loop
     * and before the request goes out, so reading it proves the same thing against the real
     * object and holds on any JDK.
     */
    @Autowired
    private ContactPolicyClient policyClient;

    @Test
    @DisplayName("A dry run plans real messages and never touches the policy service")
    void dryRunPlansWithoutSending() {
        long checksBefore = policyClient.checksMade();
        OutreachRunResponse run = outreachService.run(DATE, true);

        assertThat(run.id()).isNotNull();
        assertThat(run.dryRun()).isTrue();
        assertThat(policyClient.checksMade())
                .as("a dry run must not reach the contact-policy service: being allowed there "
                        + "spends the member's 24-hour allowance")
                .isEqualTo(checksBefore);
        assertThat(run.plansMade()).isGreaterThan(1_000);
        assertThat(run.outcomeCounts().getOrDefault(OutreachOutcome.SENT.name(), 0L)).isZero();
        assertThat(run.outcomeCounts().get(OutreachOutcome.PLANNED.name())).isGreaterThan(500);
    }

    @Test
    @DisplayName("Nobody is both called and messaged on the same day")
    void noDoubleContact() {
        Set<String> called = morningListService.assess(DATE).calledMemberIds();
        OutreachRunResponse run = outreachService.run(DATE, true);

        assertThat(planned(run))
                .extracting(OutreachAttemptEntity::getMemberId)
                .doesNotContainAnyElementsOf(called);
    }

    @Test
    @DisplayName("Every planned message is engagement, with a scheduled time and one channel")
    void messagesAreWellFormed() {
        assertThat(planned(outreachService.run(DATE, true))).allSatisfy(attempt -> {
            assertThat(attempt.getCategory()).isEqualTo(MessageCategory.ENGAGEMENT);
            assertThat(attempt.getChannel()).isNotNull();
            assertThat(attempt.getChannel().isAutomated()).isTrue();
            assertThat(attempt.getSendAt()).isNotNull();
            assertThat(attempt.getTemplateId()).isNotBlank();
        });
    }

    @Test
    @DisplayName("Members past recovery are recorded as suppressed rather than silently dropped")
    void suppressionIsRecorded() {
        OutreachRunResponse run = outreachService.run(DATE, true);

        List<OutreachAttemptEntity> suppressed = attempts(run).stream()
                .filter(a -> a.getOutcome() == OutreachOutcome.SUPPRESSED_BY_ENGINE)
                .toList();

        assertThat(suppressed).isNotEmpty();
        assertThat(suppressed).allSatisfy(a -> assertThat(a.getSuppressionReason()).isNotBlank());
        assertThat(suppressed).anySatisfy(
                a -> assertThat(a.getSuppressionReason()).contains("beyond the point"));
        assertThat(run.engineSuppressionReasons()).isNotEmpty();
    }

    @Test
    @DisplayName("The holdout is recorded on the run so the comparison can be reconstructed")
    void holdoutIsRecorded() {
        OutreachRunResponse run = outreachService.run(DATE, true);

        assertThat(run.outcomeCounts().get(OutreachOutcome.HELD_OUT.name())).isGreaterThan(0L);
    }

    @Test
    @DisplayName("The run summary is usable straight from the service, with no lazy loading left")
    void historyIsMappedInsideTheTransaction() {
        outreachService.run(DATE, true);

        List<OutreachRunResponse> history = outreachService.history();

        assertThat(history).isNotEmpty();
        assertThat(history.getFirst().outcomeCounts()).isNotEmpty();
        assertThat(outreachService.findRun(history.getFirst().id(), true).attempts()).isNotEmpty();
    }

    private List<OutreachAttemptEntity> attempts(OutreachRunResponse run) {
        return attemptRepository.findByRunId(run.id());
    }

    private List<OutreachAttemptEntity> planned(OutreachRunResponse run) {
        return attempts(run).stream()
                .filter(a -> a.getOutcome() == OutreachOutcome.PLANNED)
                .toList();
    }
}
