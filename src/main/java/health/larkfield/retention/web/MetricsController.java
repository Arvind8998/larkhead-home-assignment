package health.larkfield.retention.web;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.ingest.CsvIngestRunner;
import health.larkfield.retention.ingest.CsvIngestService;
import health.larkfield.retention.metrics.EngagementMetricsService;
import health.larkfield.retention.policy.ContactPolicyClient;
import health.larkfield.retention.web.dto.ClientEngagementDto;
import health.larkfield.retention.web.dto.IngestStatusDto;
import health.larkfield.retention.web.dto.MeasurementSummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/metrics")
@RequiredArgsConstructor
@Tag(name = "Metrics", description = "Client engagement, the holdout, and load status.")
public class MetricsController {

    private final EngagementMetricsService metricsService;
    private final CsvIngestRunner ingestRunner;
    private final ContactPolicyClient policyClient;
    private final LarkfieldProperties properties;

    @GetMapping("/clients")
    @Operation(summary = "Engagement per employer or health plan",
            description = "Renewals hang on these numbers, so a change in approach shows up here first.")
    public List<ClientEngagementDto> clients(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return metricsService.byClient(resolve(date));
    }

    @GetMapping("/measurement")
    @Operation(summary = "The holdout, and whether it is still balanced")
    public MeasurementSummaryDto measurement(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return metricsService.measurement(resolve(date));
    }

    @GetMapping("/status")
    @Operation(summary = "What loaded, and whether the policy service is up")
    public IngestStatusDto status() {
        CsvIngestService.IngestSummary summary = ingestRunner.summary();
        return IngestStatusDto.builder()
                .clients(summary == null ? 0 : summary.clients())
                .members(summary == null ? 0 : summary.members())
                .coachAssignments(summary == null ? 0 : summary.coachAssignments())
                .appEvents(summary == null ? 0 : summary.appEvents())
                .messages(summary == null ? 0 : summary.messages())
                .outreachRecords(summary == null ? 0 : summary.outreachRecords())
                .consentEvents(summary == null ? 0 : summary.consentEvents())
                .loadMillis(summary == null ? 0 : summary.millis())
                .contactPolicyReachable(policyClient.isReachable())
                .policyChecksMade(policyClient.checksMade())
                .policyRetriesMade(policyClient.retriesMade())
                .build();
    }

    private LocalDate resolve(LocalDate date) {
        return date != null ? date : properties.getDefaultListDate();
    }
}
