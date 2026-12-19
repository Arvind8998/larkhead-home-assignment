package health.larkfield.retention.web;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.outreach.OutreachService;
import health.larkfield.retention.web.dto.OutreachRunResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/outreach")
@RequiredArgsConstructor
@Tag(name = "Outreach", description = "Policy-checked automated messages for members not called.")
public class OutreachController {

    private final OutreachService outreachService;
    private final LarkfieldProperties properties;

    @PostMapping("/runs")
    @Operation(summary = "Run the automated outreach path for a day",
            description = """
                    Every message is checked with the contact-policy service first. A dry run
                    plans everything and records it without calling that service, because the
                    service counts an allow as a send.""")
    public ResponseEntity<OutreachRunResponse> run(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean dryRun) {
        LocalDate day = date != null ? date : properties.getDefaultListDate();
        return ResponseEntity.status(HttpStatus.CREATED).body(outreachService.run(day, dryRun));
    }

    @GetMapping("/runs")
    @Operation(summary = "Previous runs, most recent first")
    public List<OutreachRunResponse> history() {
        return outreachService.history();
    }

    @GetMapping("/runs/{id}")
    @Operation(summary = "One run, optionally with every member-level decision")
    public OutreachRunResponse run(@PathVariable Long id,
                                   @RequestParam(defaultValue = "false") boolean includeAttempts) {
        return outreachService.findRun(id, includeAttempts);
    }
}
