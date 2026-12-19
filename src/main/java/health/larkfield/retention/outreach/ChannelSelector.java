package health.larkfield.retention.outreach;

import health.larkfield.retention.domain.enums.Channel;
import health.larkfield.retention.engagement.EngagementSnapshot;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Picks the single channel to ask the policy service about.
 *
 * <p>One channel, not a list to work through. The policy service treats an allow as a send,
 * so probing channels until one is permitted would consume the member's daily allowance on
 * messages that never left the building. We choose the best available channel up front,
 * ask once, and accept the answer.
 *
 * <p>Order of preference: push and in-app first, because they are free, unobtrusive and
 * land where the member already is; email next; SMS last. SMS costs money, arrives at a
 * phone, and is the channel members opt out of most — in the extract, SMS opt-outs outnumber
 * push and email opt-outs combined.
 */
@Component
public class ChannelSelector {

    private static final List<Channel> PREFERENCE = List.of(
            Channel.PUSH, Channel.IN_APP, Channel.EMAIL, Channel.SMS);

    /**
     * The channel to use, or empty when every channel is refused.
     *
     * <p>Opt-outs are filtered here as well as by the policy service. Asking about a channel
     * we already know is refused wastes a call on a certain block, and at ten times the
     * member base that is tens of thousands of pointless requests a day against a service
     * another team has to keep up.
     */
    public Optional<Channel> select(EngagementSnapshot snapshot) {
        for (Channel channel : PREFERENCE) {
            if (snapshot.optedOut(channel)) {
                continue;
            }
            if (channel == Channel.PUSH && !hasDevice(snapshot)) {
                continue;
            }
            return Optional.of(channel);
        }
        return Optional.empty();
    }

    private boolean hasDevice(EngagementSnapshot snapshot) {
        return snapshot.deviceOs() != null && !snapshot.deviceOs().isBlank();
    }
}
