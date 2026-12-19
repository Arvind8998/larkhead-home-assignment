package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One named step in the arithmetic behind a member's priority.")
public record ScoreFactorDto(String label, String detail, double multiplier, double contribution) {
}
