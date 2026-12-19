package health.larkfield.retention.domain.model;

import health.larkfield.retention.domain.enums.SenderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "chat_message", indexes = {
        @Index(name = "idx_message_member_time", columnList = "member_id,sent_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatMessageEntity {

    @Id
    @Column(name = "message_id", length = 24, nullable = false)
    private String messageId;

    /** One thread per member per counterpart; suffix is {@code -coach} or {@code -ai}. */
    @Column(name = "thread_id", length = 32, nullable = false)
    private String threadId;

    @Column(name = "member_id", length = 16, nullable = false)
    private String memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender_type", length = 16, nullable = false)
    private SenderType senderType;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;
}
