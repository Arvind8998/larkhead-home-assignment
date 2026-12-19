package health.larkfield.retention.outreach;

import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.enums.PolicyDecision;
import health.larkfield.retention.domain.model.OutreachAttemptEntity;
import health.larkfield.retention.domain.model.OutreachRunEntity;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.engagement.EngagementSnapshotService;
import health.larkfield.retention.policy.ContactPolicyClient;
import health.larkfield.retention.policy.PolicyCheckResponse;
import health.larkfield.retention.policy.PolicyUnavailableException;
import health.larkfield.retention.repository.OutreachRunRepository;
import health.larkfield.retention.web.error.NotFoundException;
import health.larkfield.retention.scoring.MorningListService;
import health.larkfield.retention.web.dto.OutreachRunResponse;
import health.larkfield.retention.web.mapper.OutreachMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Runs the automated outreach path for a day: plan, ask policy, record what happened.
 *
 * <p>Every automated message goes through {@link ContactPolicyClient} before anything is
 * handed to delivery, with no exceptions and no bypass — the policy service is owned by
 * another team and is the only authority on whether a member may be contacted.
 *
 * <p>Delivery itself is out of scope and deliberately so: this records an intent to send.
 * Wiring a real sender in means replacing {@link #deliver} and nothing else.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OutreachService {

    private final EngagementSnapshotService snapshotService;
    private final MorningListService morningListService;
    private final OutreachPlanner planner;
    private final ContactPolicyClient policyClient;
    private final OutreachRunRepository runRepository;
    private final OutreachMapper mapper;

    /**
     * @param dryRun when true, plans and records everything but never calls the policy
     *               service — because asking is not free, an allow counts as a send
     */
    @Transactional
    public OutreachRunResponse run(LocalDate date, boolean dryRun) {
        // Built once and shared: scoring the day and planning outreach both need these, and
        // building them twice was the bulk of the run's cost.
        List<EngagementSnapshot> snapshots = snapshotService.buildFor(date);
        Set<String> called = morningListService.assess(date, snapshots).calledMemberIds();
        List<OutreachPlan> plans = planner.plan(snapshots, called, date);

        OutreachRunEntity run = OutreachRunEntity.builder()
                .targetDate(date)
                .startedAt(Instant.now())
                .dryRun(dryRun)
                .candidatesConsidered(snapshots.size())
                .attempts(new ArrayList<>())
                .build();

        for (OutreachPlan plan : plans) {
            run.getAttempts().add(execute(run, plan, dryRun));
        }
        run.setFinishedAt(Instant.now());

        OutreachRunEntity saved = runRepository.save(run);
        if (!dryRun && policyClient.circuitIsOpen()) {
            log.warn("The contact-policy service went down during run {}; "
                    + "members after that point were skipped without being contacted.", saved.getId());
        }
        log.info("Outreach run {} for {}: {} planned, {} sent, {} blocked by policy, "
                        + "{} not cleared (policy unavailable), {} suppressed by the engine, {} held out{}",
                saved.getId(), date, plans.size(),
                count(saved, OutreachOutcome.SENT),
                count(saved, OutreachOutcome.BLOCKED_BY_POLICY),
                count(saved, OutreachOutcome.POLICY_UNAVAILABLE),
                count(saved, OutreachOutcome.SUPPRESSED_BY_ENGINE),
                count(saved, OutreachOutcome.HELD_OUT),
                dryRun ? " (dry run)" : "");
        return mapper.toRunResponse(saved, false);
    }

    private OutreachAttemptEntity execute(OutreachRunEntity run, OutreachPlan plan, boolean dryRun) {
        OutreachAttemptEntity.OutreachAttemptEntityBuilder attempt = OutreachAttemptEntity.builder()
                .run(run)
                .memberId(plan.memberId())
                .recordedAt(Instant.now());

        if (!plan.readyToCheck()) {
            return attempt
                    .outcome(plan.suppressedAs())
                    .suppressionReason(truncate(plan.suppressionReason(),
                            OutreachAttemptEntity.SUPPRESSION_REASON_MAX))
                    .build();
        }

        attempt.channel(plan.channel())
                .category(plan.template().category())
                .templateId(plan.template().templateId())
                .sendAt(plan.sendAt());

        if (dryRun) {
            return attempt
                    .outcome(OutreachOutcome.PLANNED)
                    .suppressionReason("Dry run: the policy service was not called")
                    .build();
        }

        try {
            PolicyCheckResponse response = policyClient.check(
                    plan.memberId(), plan.channel(), plan.template().category(), plan.sendAt());

            if (response.allowed()) {
                deliver(plan);
                return attempt
                        .policyDecision(PolicyDecision.ALLOW)
                        .outcome(OutreachOutcome.SENT)
                        .build();
            }
            return attempt
                    .policyDecision(PolicyDecision.BLOCK)
                    .policyReason(truncate(response.reason(), OutreachAttemptEntity.POLICY_REASON_MAX))
                    .outcome(OutreachOutcome.BLOCKED_BY_POLICY)
                    .build();

        } catch (PolicyUnavailableException e) {
            // No answer means no send. Skipping a member for a day is recoverable;
            // sending without clearance is not.
            //
            // The short reason code is stored, not the message: the message names the member
            // and the circuit's reopen time, so storing it would give every member a unique
            // value and turn the run summary into a thousand buckets of one.
            // One line per member is right when the service is answering and failing a
            // few of them. When the circuit is open it is 939 identical lines that bury
            // the one line explaining why — the client already logged the outage once,
            // and the run summary carries the count.
            if (PolicyUnavailableException.CIRCUIT_OPEN.equals(e.reason())
                    || PolicyUnavailableException.REQUEST_REJECTED.equals(e.reason())) {
                log.debug("Skipping {}: {}", plan.memberId(), e.getMessage());
            } else {
                log.warn("Skipping {}: {}", plan.memberId(), e.getMessage());
            }
            return attempt
                    .policyDecision(PolicyDecision.UNAVAILABLE)
                    .policyReason(e.reason())
                    .outcome(OutreachOutcome.POLICY_UNAVAILABLE)
                    .build();
        }
    }

    /**
     * Hands the cleared message to delivery. There is no delivery system in this exercise,
     * so it is logged; the policy check above is the part that had to be real.
     */
    private void deliver(OutreachPlan plan) {
        log.debug("Delivering {} to {} on {} at {}",
                plan.template().templateId(), plan.memberId(), plan.channel(), plan.sendAt());
    }

    /**
     * Mapping happens inside the transaction on purpose.
     *
     * <p>{@code attempts} is a lazy collection and {@code open-in-view} is off, so touching it
     * from a controller after the transaction has closed throws
     * {@code LazyInitializationException} — which is exactly what it did. Returning finished
     * DTOs from here keeps the session open for the one place that needs it, without opening
     * it for every request or fetching thousands of rows eagerly on a list endpoint.
     */
    @Transactional(readOnly = true)
    public List<OutreachRunResponse> history() {
        return runRepository.findAllByOrderByStartedAtDesc().stream()
                .map(run -> mapper.toRunResponse(run, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public OutreachRunResponse findRun(Long id, boolean includeAttempts) {
        OutreachRunEntity run = runRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("No outreach run with id " + id));
        return mapper.toRunResponse(run, includeAttempts);
    }

    /**
     * Reasons come from another team's service and from our own message strings; neither is
     * worth failing a run of a thousand members over.
     */
    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 1) + "\u2026";
    }

    private static long count(OutreachRunEntity run, OutreachOutcome outcome) {
        return run.getAttempts().stream().filter(a -> a.getOutcome() == outcome).count();
    }
}
