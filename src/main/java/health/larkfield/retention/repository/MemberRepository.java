package health.larkfield.retention.repository;

import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.model.MemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface MemberRepository extends JpaRepository<MemberEntity, String> {

    List<MemberEntity> findByStatusAndEnrolledAtLessThan(MemberStatus status, Instant enrolledBefore);

    long countByStatus(MemberStatus status);
}
