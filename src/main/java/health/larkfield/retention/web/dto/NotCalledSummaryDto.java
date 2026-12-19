package health.larkfield.retention.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

@Builder
@Schema(description = """
        What happens to the rest of the caseload. A list is only trusted if its omissions
        are visible, so every member not being called is accounted for here.""")
public record NotCalledSummaryDto(
        @Schema(description = "Active in the last day; nothing needed.")
        long steady,
        @Schema(description = "At risk, below the call cut-off, handed to automated outreach.")
        long atRiskHandedToAutomation,
        @Schema(description = "Silent long enough that neither a call nor a message recovers them.")
        long beyondRecovery,
        @Schema(description = "Held back deliberately so the effect of all this can be measured.")
        long inMeasurementHoldout) {
}
