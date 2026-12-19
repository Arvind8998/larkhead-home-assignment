package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.OutreachAttemptEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutreachAttemptRepository extends JpaRepository<OutreachAttemptEntity, Long> {

    List<OutreachAttemptEntity> findByRunId(Long runId);

    /**
     * Members this engine has already messaged since {@code since}, used to hold our own
     * cadence independently of the policy service's 24-hour frequency rule.
     */
    @Query("""
            select distinct a.memberId
            from OutreachAttemptEntity a
            where a.recordedAt >= :since
              and a.outcome = health.larkfield.retention.domain.enums.OutreachOutcome.SENT
            """)
    List<String> findMembersSentSince(@Param("since") Instant since);
}
