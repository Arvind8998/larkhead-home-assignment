package health.larkfield.retention.domain.model;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.MessageCategory;
import health.larkfield.retention.domain.enums.SourceSystem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/** Outreach that has already gone out, loaded from {@code outreach_log.csv}. */
@Entity
@Table(name = "outreach_record", indexes = {
        @Index(name = "idx_outreach_member_time", columnList = "member_id,sent_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutreachRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "member_id", length = 16, nullable = false)
    private String memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_system", length = 32, nullable = false)
    private SourceSystem sourceSystem;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", length = 16, nullable = false)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 16, nullable = false)
    private MessageCategory category;

    @Column(name = "template_id", length = 64)
    private String templateId;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;
}
