package health.larkfield.retention.policy;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import health.larkfield.retention.domain.enums.PolicyDecision;

/** Response from {@code POST /check}. {@code reason} is present only on a block. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PolicyCheckResponse(
        @JsonProperty("decision") String decision,
        @JsonProperty("reason") String reason) {

    public boolean allowed() {
        return "allow".equalsIgnoreCase(decision);
    }

    public PolicyDecision toDecision() {
        return allowed() ? PolicyDecision.ALLOW : PolicyDecision.BLOCK;
    }
}
