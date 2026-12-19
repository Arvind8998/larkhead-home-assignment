package health.larkfield.retention.domain.model;

import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.enums.Program;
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
@Table(name = "member", indexes = {
        @Index(name = "idx_member_client", columnList = "client_id"),
        @Index(name = "idx_member_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberEntity {

    @Id
    @Column(name = "member_id", length = 16, nullable = false)
    private String memberId;

    @Column(name = "client_id", length = 16, nullable = false)
    private String clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "program", length = 16, nullable = false)
    private Program program;

    @Column(name = "enrolled_at", nullable = false)
    private Instant enrolledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private MemberStatus status;

    @Column(name = "status_changed_at")
    private Instant statusChangedAt;

    /** IANA zone captured at enrolment. Blank for some members; the policy service blocks those. */
    @Column(name = "timezone", length = 64)
    private String timezone;

    @Column(name = "device_os", length = 16)
    private String deviceOs;
}
