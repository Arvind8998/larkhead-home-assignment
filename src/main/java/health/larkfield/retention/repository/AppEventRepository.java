package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.AppEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AppEventRepository extends JpaRepository<AppEventEntity, Long> {

    @Query("""
            select e.memberId, max(e.occurredAt)
            from AppEventEntity e
            where e.occurredAt < :asOf
            group by e.memberId
            """)
    List<Object[]> findLastActivityBefore(@Param("asOf") Instant asOf);

    /** Distinct calendar days with any activity in a window, per member. */
    @Query(value = """
            select member_id, count(distinct cast(occurred_at as date))
            from app_event
            where occurred_at >= :fromTs and occurred_at < :toTs
            group by member_id
            """, nativeQuery = true)
    List<Object[]> countActiveDaysBetween(@Param("fromTs") Instant fromTs, @Param("toTs") Instant toTs);

    @Query("""
            select e.memberId, count(e)
            from AppEventEntity e
            where e.occurredAt >= :from and e.occurredAt < :to
            group by e.memberId
            """)
    List<Object[]> countEventsBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select e.memberId, count(e)
            from AppEventEntity e
            where e.occurredAt >= :from and e.occurredAt < :to
              and e.eventType in (health.larkfield.retention.domain.enums.EventType.MEAL_LOGGED,
                                  health.larkfield.retention.domain.enums.EventType.WEIGHT_LOGGED,
                                  health.larkfield.retention.domain.enums.EventType.WATER_LOGGED)
            group by e.memberId
            """)
    List<Object[]> countTrackingActionsBetween(@Param("from") Instant from, @Param("to") Instant to);

    List<AppEventEntity> findTop20ByMemberIdAndOccurredAtLessThanOrderByOccurredAtDesc(
            String memberId, Instant before);
}
