package health.larkfield.retention.repository;

import health.larkfield.retention.domain.model.ClientEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientRepository extends JpaRepository<ClientEntity, String> {
}
