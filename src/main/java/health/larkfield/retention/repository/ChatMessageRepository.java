package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.ChatMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessageEntity, String> {

    /**
     * Coach-thread messages up to {@code asOf}, oldest first. Keeping the last one per member
     * tells us who spoke last: if it was the member, nobody has replied to them.
     *
     * <p>Ordered fetch rather than a correlated {@code max()} subquery, for the reason given
     * on {@link CoachAssignmentRepository#findAssignmentsInForceAt}.
     */
    @Query("""
            select m.memberId, m.senderType, m.sentAt
            from ChatMessageEntity m
            where m.sentAt < :asOf and m.threadId like '%-coach'
            order by m.sentAt asc
            """)
    List<Object[]> findCoachThreadMessagesBefore(@Param("asOf") Instant asOf);

    List<ChatMessageEntity> findTop20ByMemberIdAndSentAtLessThanOrderBySentAtDesc(
            String memberId, Instant before);
}
