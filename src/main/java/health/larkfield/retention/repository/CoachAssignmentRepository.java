package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.CoachAssignmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface CoachAssignmentRepository extends JpaRepository<CoachAssignmentEntity, Long> {

    /**
     * Every assignment already in force at {@code asOf}, oldest first, so the caller can keep
     * the last one seen per member.
     *
     * <p>This replaced a correlated subquery that re-ran a {@code max()} per row. It was
     * correct and quadratic, and on the real extract it was a large part of a 90-second
     * request. Reducing an ordered list in memory is linear and the data is small.
     */
    @Query("""
            select a.memberId, a.coachId
            from CoachAssignmentEntity a
            where a.effectiveFrom <= :asOf
            order by a.effectiveFrom asc
            """)
    List<Object[]> findAssignmentsInForceAt(@Param("asOf") Instant asOf);

    @Query("select distinct a.coachId from CoachAssignmentEntity a order by a.coachId")
    List<String> findAllCoachIds();
}
