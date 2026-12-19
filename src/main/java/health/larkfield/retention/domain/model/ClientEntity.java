package health.larkfield.retention.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "client")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientEntity {

    @Id
    @Column(name = "client_id", length = 16, nullable = false)
    private String clientId;

    @Column(name = "name", length = 128, nullable = false)
    private String name;

    @Column(name = "launch_date")
    private LocalDate launchDate;
}
