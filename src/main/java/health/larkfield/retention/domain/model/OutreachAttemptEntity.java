package health.larkfield.retention.domain.model;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.OutreachOutcome;
import health.larkfield.retention.domain.enums.PolicyDecision;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * One member's outcome within a run: what we intended to send, what the policy service said,
 * and what actually happened. One row per member per run — we never retry a second channel
 * after an allow, because the policy service counts an allow as a send.
 */
@Entity
@Table(name = "outreach_attempt", indexes = {
        @Index(name = "idx_attempt_run", columnList = "run_id"),
        @Index(name = "idx_attempt_member", columnList = "member_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutreachAttemptEntity {

    /**
     * Reason columns are sized generously and the writer truncates to match.
     *
     * <p>They previously held 64 and 128 characters, and the longest value anything actually
     * wrote was 62 — two characters of headroom. Adding one sentence to a diagnostic message
     * overflowed the column and aborted the whole run with a {@code DataException}. A string
     * that exists only to explain something must never be able to do that.
     */
    public static final int POLICY_REASON_MAX = 255;
    public static final int SUPPRESSION_REASON_MAX = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "run_id", nullable = false)
    private OutreachRunEntity run;

    @Column(name = "member_id", length = 16, nullable = false)
    private String memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", length = 16)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 16)
    private MessageCategory category;

    @Column(name = "template_id", length = 64)
    private String templateId;

    /** When the message was scheduled to land, in UTC, chosen to sit inside local daytime. */
    @Column(name = "send_at")
    private Instant sendAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_decision", length = 16)
    private PolicyDecision policyDecision;

    @Column(name = "policy_reason", length = POLICY_REASON_MAX)
    private String policyReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", length = 32, nullable = false)
    private OutreachOutcome outcome;

    /** Why the engine suppressed it, when policy was never asked. */
    @Column(name = "suppression_reason", length = SUPPRESSION_REASON_MAX)
    private String suppressionReason;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;
}
