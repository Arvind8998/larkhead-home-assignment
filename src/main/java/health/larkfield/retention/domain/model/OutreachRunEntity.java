package health.larkfield.retention.domain.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * One execution of the automated outreach path for a given day. Kept so that operations can
 * answer "what did we send, and what did policy stop" without reading logs.
 */
@Entity
@Table(name = "outreach_run")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutreachRunEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "target_date", nullable = false)
    private LocalDate targetDate;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    /** A dry run plans and records everything but never calls the policy service. */
    @Column(name = "dry_run", nullable = false)
    private boolean dryRun;

    @Column(name = "candidates_considered", nullable = false)
    private int candidatesConsidered;

    @Builder.Default
    @OneToMany(mappedBy = "run", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OutreachAttemptEntity> attempts = new ArrayList<>();
}
