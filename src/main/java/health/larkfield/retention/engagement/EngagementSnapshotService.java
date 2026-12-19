package health.larkfield.retention.engagement;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.domain.enums.ConsentAction;
import health.larkfield.retention.domain.enums.MemberStatus;
import health.larkfield.retention.domain.enums.SenderType;
import health.larkfield.retention.domain.enums.SourceSystem;
import health.larkfield.retention.domain.model.ClientEntity;
import health.larkfield.retention.domain.model.MemberEntity;
import health.larkfield.retention.measurement.HoldoutAssigner;
import health.larkfield.retention.repository.AppEventRepository;
import health.larkfield.retention.repository.ChatMessageRepository;
import health.larkfield.retention.repository.ClientRepository;
import health.larkfield.retention.repository.CoachAssignmentRepository;
import health.larkfield.retention.repository.ConsentEventRepository;
import health.larkfield.retention.repository.MemberRepository;
import health.larkfield.retention.repository.OutreachRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds a snapshot per member for a given day.
 *
 * <p>Each underlying figure comes from one grouped query over the whole population rather
 * than a query per member: 5,000 members today, ten times that next year, and a per-member
 * round trip would not survive that.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EngagementSnapshotService {

    private final MemberRepository memberRepository;
    private final ClientRepository clientRepository;
    private final CoachAssignmentRepository coachAssignmentRepository;
    private final AppEventRepository appEventRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final OutreachRecordRepository outreachRecordRepository;
    private final ConsentEventRepository consentEventRepository;
    private final HoldoutAssigner holdoutAssigner;

    /**
     * Snapshots for every member eligible to be contacted on {@code asOfDate}.
     *
     * <p>The cut-off is midnight UTC at the start of that day: the list is built in the
     * morning, so it may only use what was known the night before. Anything later would be
     * data the coach could not have had.
     */
    @Transactional(readOnly = true)
    public List<EngagementSnapshot> buildFor(LocalDate asOfDate) {
        Instant asOf = asOfDate.atStartOfDay(ZoneOffset.UTC).toInstant();

        List<MemberEntity> members =
                memberRepository.findByStatusAndEnrolledAtLessThan(MemberStatus.ACTIVE, asOf);

        Map<String, String> clientNames = new HashMap<>();
        for (ClientEntity client : clientRepository.findAll()) {
            clientNames.put(client.getClientId(), client.getName());
        }

        Map<String, String> coachByMember =
                lastValuePerKey(coachAssignmentRepository.findAssignmentsInForceAt(asOf));
        Map<String, Instant> lastActivity =
                toInstantMap(appEventRepository.findLastActivityBefore(asOf));
        Map<String, Integer> activeDays7 = toIntMap(appEventRepository.countActiveDaysBetween(
                asOf.minus(Duration.ofDays(7)), asOf));
        Map<String, Integer> activeDays14 = toIntMap(appEventRepository.countActiveDaysBetween(
                asOf.minus(Duration.ofDays(14)), asOf));
        Map<String, Integer> events7 = toIntMap(appEventRepository.countEventsBetween(
                asOf.minus(Duration.ofDays(7)), asOf));
        Map<String, Integer> tracking7 = toIntMap(appEventRepository.countTrackingActionsBetween(
                asOf.minus(Duration.ofDays(7)), asOf));
        Map<String, Integer> automatedTouches14 = toIntMap(
                outreachRecordRepository.countAutomatedTouchesBetween(
                        asOf.minus(Duration.ofDays(14)), asOf));
        Map<String, Instant> lastAutomatedTouch =
                toInstantMap(outreachRecordRepository.findLastAutomatedTouch(asOf));
        Map<String, Instant> lastCoachCall = toInstantMap(
                outreachRecordRepository.findLastTouchBySource(asOf, SourceSystem.COACH));
        Map<String, InboundMessage> lastCoachThread =
                lastCoachThreadMessages(chatMessageRepository.findCoachThreadMessagesBefore(asOf));
        Map<String, Set<Channel>> optOuts = optOutsByMember(asOf);

        List<EngagementSnapshot> snapshots = new ArrayList<>(members.size());
        for (MemberEntity member : members) {
            String id = member.getMemberId();
            Instant last = lastActivity.get(id);
            Integer gap = last == null ? null : (int) wholeDaysBetween(last, asOf);

            InboundMessage inbound = lastCoachThread.get(id);
            boolean awaitingReply = inbound != null && inbound.senderType() == SenderType.MEMBER;
            Integer daysAwaiting = awaitingReply
                    ? (int) wholeDaysBetween(inbound.sentAt(), asOf)
                    : null;

            Instant coachCall = lastCoachCall.get(id);

            snapshots.add(EngagementSnapshot.builder()
                    .memberId(id)
                    .clientId(member.getClientId())
                    .clientName(clientNames.getOrDefault(member.getClientId(), member.getClientId()))
                    .program(member.getProgram())
                    .status(member.getStatus())
                    .enrolledAt(member.getEnrolledAt())
                    .timezone(member.getTimezone())
                    .deviceOs(member.getDeviceOs())
                    .coachId(coachByMember.get(id))
                    .tenureDays((int) wholeDaysBetween(member.getEnrolledAt(), asOf))
                    .daysSinceLastActivity(gap)
                    .lastActivityAt(last)
                    .activeDaysLast7(activeDays7.getOrDefault(id, 0))
                    .activeDaysLast14(activeDays14.getOrDefault(id, 0))
                    .eventsLast7(events7.getOrDefault(id, 0))
                    .trackingActionsLast7(tracking7.getOrDefault(id, 0))
                    .activeDaysFirstThreeDays(0)
                    .awaitingCoachReply(awaitingReply)
                    .lastInboundMessageAt(awaitingReply ? inbound.sentAt() : null)
                    .daysAwaitingReply(daysAwaiting)
                    .lastCoachCallAt(coachCall)
                    .daysSinceCoachCall(coachCall == null ? null : (int) wholeDaysBetween(coachCall, asOf))
                    .automatedTouchesLast14(automatedTouches14.getOrDefault(id, 0))
                    .lastAutomatedTouchAt(lastAutomatedTouch.get(id))
                    .optedOutChannels(optOuts.getOrDefault(id, EnumSet.noneOf(Channel.class)))
                    .heldOut(holdoutAssigner.isHeldOut(id))
                    .build());
        }
        log.debug("Built {} snapshots for {}", snapshots.size(), asOfDate);
        return snapshots;
    }

    /**
     * The consent state that stands per member and channel. Rows arrive oldest first, so the
     * last one seen for a pair wins — the same rule the policy service applies.
     */
    private Map<String, Set<Channel>> optOutsByMember(Instant asOf) {
        Map<String, ConsentAction> latest = new HashMap<>();
        for (Object[] row : consentEventRepository.findConsentEventsUpTo(asOf)) {
            latest.put(row[0] + "|" + ((Channel) row[1]).name(), (ConsentAction) row[2]);
        }
        Map<String, Set<Channel>> result = new HashMap<>();
        latest.forEach((key, action) -> {
            if (action == ConsentAction.OPT_OUT) {
                int split = key.lastIndexOf('|');
                result.computeIfAbsent(key.substring(0, split), k -> EnumSet.noneOf(Channel.class))
                        .add(Channel.valueOf(key.substring(split + 1)));
            }
        });
        return result;
    }

    /** Rows are oldest first, so the last write per member is the most recent message. */
    private static Map<String, InboundMessage> lastCoachThreadMessages(List<Object[]> rows) {
        Map<String, InboundMessage> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], new InboundMessage((SenderType) row[1], (Instant) row[2]));
        }
        return result;
    }

    private static long wholeDaysBetween(Instant from, Instant to) {
        return Duration.between(from, to).toDays();
    }

    /** Rows are oldest first, so the last write per key is the one in force. */
    private static Map<String, String> lastValuePerKey(List<Object[]> rows) {
        Map<String, String> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], (String) row[1]);
        }
        return result;
    }

    private static Map<String, Instant> toInstantMap(List<Object[]> rows) {
        Map<String, Instant> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], (Instant) row[1]);
        }
        return result;
    }

    private static Map<String, Integer> toIntMap(List<Object[]> rows) {
        Map<String, Integer> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], ((Number) row[1]).intValue());
        }
        return result;
    }

    private record InboundMessage(SenderType senderType, Instant sentAt) {
    }
}
