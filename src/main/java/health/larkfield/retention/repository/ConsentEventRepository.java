package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.ConsentEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ConsentEventRepository extends JpaRepository<ConsentEventEntity, Long> {

    /**
     * Consent changes up to {@code asOf}, oldest first. The last entry per member and channel
     * is the state that stands, which is how the policy service reads it too.
     *
     * <p>Ordered fetch rather than a correlated {@code max()} subquery, for the reason given
     * on {@link CoachAssignmentRepository#findAssignmentsInForceAt}.
     */
    @Query("""
            select c.memberId, c.channel, c.action
            from ConsentEventEntity c
            where c.occurredAt <= :asOf
            order by c.occurredAt asc
            """)
    List<Object[]> findConsentEventsUpTo(@Param("asOf") Instant asOf);
}
