package health.larkfield.retention.web;

import health.larkfield.retention.config.LarkfieldProperties;
import health.larkfield.retention.domain.model.AppEventEntity;
import health.larkfield.retention.domain.model.ChatMessageEntity;
import health.larkfield.retention.domain.model.OutreachRecordEntity;
import health.larkfield.retention.engagement.EngagementSnapshot;
import health.larkfield.retention.engagement.EngagementSnapshotService;
import health.larkfield.retention.repository.AppEventRepository;
import health.larkfield.retention.repository.ChatMessageRepository;
import health.larkfield.retention.repository.OutreachRecordRepository;
import health.larkfield.retention.scoring.RetentionScorer;
import health.larkfield.retention.web.dto.MemberDetailResponse;
import health.larkfield.retention.web.error.NotFoundException;
import health.larkfield.retention.web.mapper.MemberMapper;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
@Tag(name = "Member", description = "One member, with the history behind their score.")
public class MemberController {

    private final EngagementSnapshotService snapshotService;
    private final RetentionScorer scorer;
    private final MemberMapper memberMapper;
    private final MorningListMapper morningListMapper;
    private final AppEventRepository appEventRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final OutreachRecordRepository outreachRecordRepository;
    private final LarkfieldProperties properties;

    @GetMapping("/{memberId}")
    @Operation(summary = "A member's assessment and recent history")
    public MemberDetailResponse member(
            @PathVariable String memberId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate day = date != null ? date : properties.getDefaultListDate();
        Instant asOf = day.atStartOfDay(ZoneOffset.UTC).toInstant();

        EngagementSnapshot snapshot = snapshotService.buildFor(day).stream()
                .filter(s -> s.memberId().equals(memberId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException(
                        "No active member %s on %s".formatted(memberId, day)));

        return MemberDetailResponse.builder()
                .member(memberMapper.toSummary(snapshot))
                .coachId(snapshot.coachId())
                .assessment(morningListMapper.toCandidate(scorer.score(snapshot)))
                .recentActivity(timeline(memberId, asOf))
                .build();
    }

    /** The three event sources interleaved, so the score can be checked against what happened. */
    private List<MemberDetailResponse.TimelineEntryDto> timeline(String memberId, Instant asOf) {
        List<MemberDetailResponse.TimelineEntryDto> entries = new ArrayList<>();

        for (AppEventEntity e : appEventRepository
                .findTop20ByMemberIdAndOccurredAtLessThanOrderByOccurredAtDesc(memberId, asOf)) {
            entries.add(MemberDetailResponse.TimelineEntryDto.builder()
                    .at(e.getOccurredAt())
                    .kind("app")
                    .detail(humanise(e.getEventType().name()))
                    .build());
        }
        for (ChatMessageEntity m : chatMessageRepository
                .findTop20ByMemberIdAndSentAtLessThanOrderBySentAtDesc(memberId, asOf)) {
            entries.add(MemberDetailResponse.TimelineEntryDto.builder()
                    .at(m.getSentAt())
                    .kind("message")
                    .detail("Message from " + humanise(m.getSenderType().name()).toLowerCase())
                    .build());
        }
        for (OutreachRecordEntity o : outreachRecordRepository
                .findTop20ByMemberIdAndSentAtLessThanOrderBySentAtDesc(memberId, asOf)) {
            entries.add(MemberDetailResponse.TimelineEntryDto.builder()
                    .at(o.getSentAt())
                    .kind("outreach")
                    .detail("%s via %s (%s)".formatted(
                            o.getTemplateId() == null ? "Outreach" : o.getTemplateId(),
                            o.getChannel().name().toLowerCase(),
                            o.getSourceSystem().name().toLowerCase()))
                    .build());
        }
        entries.sort(Comparator.comparing(MemberDetailResponse.TimelineEntryDto::at).reversed());
        return entries.stream().limit(30).toList();
    }

    private static String humanise(String enumName) {
        String spaced = enumName.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
