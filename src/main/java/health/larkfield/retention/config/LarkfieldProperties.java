package health.larkfield.retention.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Everything an operator would want to change without a code change. The scoring weights in
 * particular are expected to move as the team learns which calls land, so they are
 * configuration rather than constants buried in a service.
 */
@ConfigurationProperties(prefix = "larkfield")
@Validated
@Getter
@Setter
public class LarkfieldProperties {

    @NotNull
    private Ingest ingest = new Ingest();
    @NotNull
    private Scoring scoring = new Scoring();
    @NotNull
    private Outreach outreach = new Outreach();
    @NotNull
    private Policy policy = new Policy();
    @NotNull
    private Measurement measurement = new Measurement();

    /** The day the morning list is built for. The data ends 2026-11-29. */
    @NotNull
    private LocalDate defaultListDate = LocalDate.of(2026, 11, 30);

    @Getter
    @Setter
    public static class Ingest {
        /** Directory holding the CSVs. */
        @NotBlank
        private String dataDirectory = "./data";
        /** JDBC batch size for the large event tables. */
        @Min(100)
        private int batchSize = 2000;
    }

    @Getter
    @Setter
    public static class Scoring {
        /** Calls a coach can realistically make in a day. The list never exceeds this. */
        @Min(1)
        @Max(500)
        private int dailyCallCapacity = 30;

        /**
         * The bar a member has to clear to be worth a coach's call.
         *
         * <p>This is what stops the list filling its thirty slots regardless. On the data
         * provided, ranking without a floor puts 359 members on call lists who had used the
         * app that same day — the coaching lead's "they'll stop using it within a week",
         * arriving on day one. A list of ten calls that are all worth making beats a list of
         * thirty that is three-quarters filler.
         */
        private double minimumScoreToCall = 0.25;

        /** How many near-misses to show beneath the list when capacity is left over. */
        @Min(0)
        private int nextInLineToShow = 15;

        /**
         * Beyond this many days of silence a member is treated as unreachable by phone:
         * observed self-return drops below 10% at 7 days and below 1% by 14, and a call
         * cannot be shown to recover that population. They move to low-frequency win-back.
         */
        @Min(1)
        private int reachabilityHorizonDays = 13;

        /** Tenure window where the drop-off is steepest; members here are scored as fragile. */
        @Min(0)
        private int fragileTenureFromDay = 4;
        @Min(1)
        private int fragileTenureToDay = 7;

        /** Multipliers applied on top of the base expected-save score. */
        private double fragileTenureMultiplier = 1.35;
        private double clinicalProgramMultiplier = 1.15;
        private double automationExhaustedMultiplier = 1.20;
        private double noTimezoneMultiplier = 1.25;

        /** A member who wrote to their coach and got no reply jumps the queue by this much. */
        private double awaitingReplyBonus = 0.45;
        /** Only counts while the apology is still worth making. */
        @Min(1)
        private int awaitingReplyMaxAgeDays = 10;

        /** Automated touches in 14 days above which automation is treated as exhausted. */
        @Min(1)
        private int automationExhaustedTouchThreshold = 5;

        /** A member enrolled this long with no event at all is a failed activation. */
        @Min(1)
        private int neverActivatedMinTenureDays = 1;
        private double neverActivatedScore = 0.72;

        /** Do not call the same member two days running unless nothing else is left. */
        @Min(0)
        private int recentCallCooldownDays = 3;
    }

    @Getter
    @Setter
    public static class Outreach {
        /** Members silent for at least this many days are worth a nudge. */
        @Min(1)
        private int minGapDays = 2;
        /** Past this, messaging buys opt-outs rather than engagement. */
        @Min(1)
        private int maxGapDays = 13;
        /** Gap at which a nudge becomes a win-back and the cadence slows. */
        @Min(1)
        private int winbackGapThresholdDays = 6;
        /** Our own cadence, stricter than the policy service's 24-hour rule. */
        @Min(1)
        private int minDaysBetweenEngineMessages = 3;
        @Min(1)
        private int minDaysBetweenWinbackMessages = 7;
        /** Local time of day the message is scheduled for, to stay clear of quiet hours. */
        @NotNull
        private LocalTime preferredLocalSendTime = LocalTime.of(9, 30);
        /** Safety valve so a misconfigured run cannot message the whole book. */
        @Min(1)
        private int maxMessagesPerRun = 5000;
    }

    @Getter
    @Setter
    public static class Policy {
        @NotBlank
        private String baseUrl = "http://localhost:8080";
        @NotNull
        private Duration connectTimeout = Duration.ofSeconds(2);
        @NotNull
        private Duration readTimeout = Duration.ofSeconds(5);
        /**
         * Retries apply only to transport failures and 5xx, where the service states it did
         * not process the request. An allow is never retried: the service counts it as a send.
         */
        @Min(0)
        @Max(5)
        private int maxRetries = 3;
        @NotNull
        private Duration retryBackoff = Duration.ofMillis(200);

        /**
         * Consecutive failures after which we stop calling the service at all for a while.
         *
         * <p>Without this, a service that is simply down costs every member the full retry
         * ladder before they are skipped. On a run of a thousand members that is twenty
         * minutes of waiting to achieve nothing, and it keeps hammering a dependency that is
         * already in trouble. Once the circuit opens the rest of the run fails fast and is
         * recorded honestly as POLICY_UNAVAILABLE.
         */
        @Min(1)
        private int circuitBreakerThreshold = 8;

        /** How long the circuit stays open before one request is allowed through to test. */
        @NotNull
        private Duration circuitBreakerCooldown = Duration.ofSeconds(30);
    }

    @Getter
    @Setter
    public static class Measurement {
        /**
         * Share of members held back from outreach so the effect can be measured. The brief
         * asks whether this worked in six weeks; without a holdout chosen now, that question
         * has no answer later.
         */
        @Min(0)
        @Max(50)
        private int holdoutPercent = 10;
        /** AUTOMATED holds back only machine messages; ALL also holds back coach calls. */
        @NotNull
        private HoldoutScope holdoutScope = HoldoutScope.AUTOMATED;
        /** Changing this reshuffles which members are held out; keep it fixed for a trial. */
        @NotBlank
        private String holdoutSalt = "larkfield-retention-2026";
    }

    public enum HoldoutScope {
        AUTOMATED,
        ALL
    }
}
