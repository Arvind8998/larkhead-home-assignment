package health.larkfield.retention.web;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.metrics.EngagementMetricsService;
import health.larkfield.retention.scoring.MorningListService;
import health.larkfield.retention.web.dto.CoachSummaryDto;
import health.larkfield.retention.web.dto.DayOverviewDto;
import health.larkfield.retention.web.dto.MorningListResponse;
import health.larkfield.retention.web.error.NotFoundException;
import health.larkfield.retention.web.mapper.MorningListMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Morning list", description = "Who each coach should call today, and why.")
public class MorningListController {

    private final MorningListService morningListService;
    private final EngagementMetricsService metricsService;
    private final MorningListMapper mapper;
    private final LarkfieldProperties properties;

    @GetMapping("/coaches")
    @Operation(summary = "Coaches, most urgent first")
    public List<CoachSummaryDto> coaches(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return metricsService.coachSummaries(resolve(date));
    }

    @GetMapping("/coaches/{coachId}/morning-list")
    @Operation(summary = "One coach's calls for one day, with everyone left off accounted for")
    public MorningListResponse morningList(
            @PathVariable String coachId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate day = resolve(date);
        return morningListService.forCoach(day, coachId)
                .map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException(
                        "No caseload for coach %s on %s".formatted(coachId, day)));
    }

    @GetMapping("/overview")
    @Operation(summary = "How the whole book looks on one day")
    public DayOverviewDto overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return metricsService.overview(resolve(date));
    }

    private LocalDate resolve(LocalDate date) {
        return date != null ? date : properties.getDefaultListDate();
    }
}
