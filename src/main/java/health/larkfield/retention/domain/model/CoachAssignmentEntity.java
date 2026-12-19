package health.larkfield.retention.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A member can be reassigned, so this is one row per assignment. The current coach is the
 * assignment with the latest {@code effectiveFrom} at or before the date being scored.
 */
@Entity
@Table(name = "coach_assignment", indexes = {
        @Index(name = "idx_assignment_member", columnList = "member_id"),
        @Index(name = "idx_assignment_coach", columnList = "coach_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CoachAssignmentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "member_id", length = 16, nullable = false)
    private String memberId;

    @Column(name = "coach_id", length = 16, nullable = false)
    private String coachId;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;
}
