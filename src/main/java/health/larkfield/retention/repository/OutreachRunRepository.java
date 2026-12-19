package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.OutreachRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutreachRunRepository extends JpaRepository<OutreachRunEntity, Long> {

    List<OutreachRunEntity> findAllByOrderByStartedAtDesc();
}
