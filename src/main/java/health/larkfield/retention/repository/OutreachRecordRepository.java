package health.larkfield.retention.repository;

import health.larkfield.retention.domain.enums.SourceSystem;
import health.larkfield.retention.domain.model.OutreachRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutreachRecordRepository extends JpaRepository<OutreachRecordEntity, Long> {

    @Query("""
            select o.memberId, count(o)
            from OutreachRecordEntity o
            where o.sentAt >= :from and o.sentAt < :to
              and o.sourceSystem <> health.larkfield.retention.domain.enums.SourceSystem.COACH
            group by o.memberId
            """)
    List<Object[]> countAutomatedTouchesBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select o.memberId, max(o.sentAt)
            from OutreachRecordEntity o
            where o.sentAt < :asOf and o.sourceSystem = :source
            group by o.memberId
            """)
    List<Object[]> findLastTouchBySource(@Param("asOf") Instant asOf, @Param("source") SourceSystem source);

    @Query("""
            select o.memberId, max(o.sentAt)
            from OutreachRecordEntity o
            where o.sentAt < :asOf
              and o.sourceSystem <> health.larkfield.retention.domain.enums.SourceSystem.COACH
            group by o.memberId
            """)
    List<Object[]> findLastAutomatedTouch(@Param("asOf") Instant asOf);

    List<OutreachRecordEntity> findTop20ByMemberIdAndSentAtLessThanOrderBySentAtDesc(
            String memberId, Instant before);
}
