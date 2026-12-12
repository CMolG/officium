package com.javadaba.apps.api.officium;

import com.javadaba.contexts.officium.application.SessionUsageService;
import com.javadaba.contexts.officium.application.StartContextRecorder;
import com.javadaba.contexts.officium.domain.LongPrompt;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.QuotaReading;
import com.javadaba.contexts.officium.domain.SessionStart;
import com.javadaba.contexts.officium.domain.TimeConcept;
import com.javadaba.contexts.officium.domain.TokenUsage;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * {@code POST /officium/v1/agent-sessions} (JAVA-245, contract §8.4): the harness reporting the whole session
 * its agent spent on cards, with the tokens and model of each span, signed with the account's
 * heartbeat token (§4.2). Not in {@code IpRateLimitFilter}, for the heartbeat's reason: authenticated,
 * and sent once per turn.
 */
@Path("/officium/v1/agent-sessions")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumSessionUsageResource {

    private static final String BEARER = "Bearer ";

    private final SessionUsageService usage;

    public OfficiumSessionUsageResource(SessionUsageService usage) {
        this.usage = usage;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public SessionUsageService.Result report(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
            UsageReport report) {
        String token = authorization != null && authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())
                ? authorization.substring(BEARER.length()).strip()
                : null;
        UsageReport body = report == null ? new UsageReport(null, null, null, null, null, null, null, null) : report;
        List<SessionUsageService.Track> tracks = body.tracks() == null
                ? null
                : body.tracks().stream().map(OfficiumSessionUsageResource::track).toList();
        int unknown = body.tracks() == null
                ? 0
                : (int) body.tracks().stream().filter(t -> Usage.of(t.usage()) == Usage.UNKNOWN).count();
        return usage.report(token, body.session(), body.machine(), body.attended(), body.kind(), quota(body.quota()),
                start(body.start()), tracks, body.seq(), unknown);
    }

    /**
     * card://JAVA-2603: what a track's token counts are. {@code known} (the default) is what the transcript recorded;
     * {@code unknown} means some of its model calls carried no usage, so its counts are a floor and the session stays
     * pending until a complete report reconciles it; {@code verified-zero} is a track the transcript proves made no
     * model call, the only way a track says zero.
     */
    enum Usage {
        KNOWN, UNKNOWN, VERIFIED_ZERO;

        static Usage of(String wire) {
            return switch (wire == null ? "known" : wire) {
                case "known" -> KNOWN;
                case "unknown" -> UNKNOWN;
                case "verified-zero" -> VERIFIED_ZERO;
                default -> throw OfficiumException.badRequest("invalid_usage",
                        "usage is known, unknown or verified-zero");
            };
        }
    }

    private static StartContextRecorder.Start start(StartPart part) {
        return part == null
                ? null
                : new StartContextRecorder.Start(part.clientVersion(), part.model(),
                        count(part.inputTokens()), count(part.cacheReadTokens()), count(part.cacheWrite5mTokens()),
                        count(part.cacheWrite1hTokens()), part.tools() == null
                                ? null
                                : part.tools().stream()
                                        .map(t -> new SessionStart.ToolSurface(t.server(), t.tools(), t.chars(),
                                                t.deferred()))
                                        .toList());
    }

    private static List<QuotaReading> quota(QuotaPart part) {
        if (part == null || part.readings() == null) {
            return null;
        }
        try {
            return part.readings().stream().map(r -> new QuotaReading(r.at(), r.fiveHour(), r.fiveHourResetsAt(),
                    r.sevenDay(), r.sevenDayResetsAt())).toList();
        } catch (IllegalArgumentException ex) {
            throw OfficiumException.badRequest("invalid_usage",
                    "A quota reading is a time and utilizations of 0 to 100");
        }
    }

    private static SessionUsageService.Track track(UsageTrack track) {
        TokenUsage tokens;
        try {
            tokens = new TokenUsage(count(track.tokensIn()), count(track.cachedTokensIn()),
                    count(track.reasoningTokens()), count(track.tokensOut()),
                    count(track.cacheWrite5mTokens()), count(track.cacheWrite1hTokens()),
                    longPrompt(track.longPrompt()), serviceTier(track.serviceTier()), track.longPromptAbove());
        } catch (IllegalArgumentException ex) {
            throw OfficiumException.badRequest("invalid_usage", "Token counts cannot be negative");
        }
        if (Usage.of(track.usage()) == Usage.VERIFIED_ZERO && (tokens.tokensIn() > 0 || tokens.tokensOut() > 0
                || tokens.cachedTokensIn() > 0 || tokens.reasoningTokens() > 0)) {
            throw OfficiumException.badRequest("invalid_usage", "A verified-zero track carries no tokens");
        }
        if (tokens.cacheWrite5mTokens() + tokens.cacheWrite1hTokens() > tokens.tokensIn()) {
            throw OfficiumException.badRequest("invalid_usage",
                    "Cache writes cannot exceed the input they are part of");
        }
        requireLongPartWithinTotals(tokens);
        return new SessionUsageService.Track(track.projectId(), track.card(), track.subagent(), track.model(),
                track.effort(), track.startedAt(), track.endedAt(), tokens, concept(track.concept()),
                track.provider());
    }

    private static String serviceTier(String tier) {
        return tier == null ? null : tier.substring(0, Math.min(tier.length(), 20));
    }

    private static LongPrompt longPrompt(LongPromptPart part) {
        return part == null
                ? LongPrompt.ZERO
                : new LongPrompt(count(part.tokensIn()), count(part.cachedTokensIn()),
                        count(part.tokensOut()), count(part.cacheWrite5mTokens()), count(part.cacheWrite1hTokens()));
    }

    private static void requireLongPartWithinTotals(TokenUsage tokens) {
        LongPrompt part = tokens.longPrompt();
        if (part.tokensIn() > tokens.tokensIn() || part.cachedTokensIn() > tokens.cachedTokensIn()
                || part.tokensOut() > tokens.tokensOut() || part.cacheWrite5mTokens() > tokens.cacheWrite5mTokens()
                || part.cacheWrite1hTokens() > tokens.cacheWrite1hTokens()) {
            throw OfficiumException.badRequest("invalid_usage",
                    "The long-prompt part cannot exceed the track's totals");
        }
        if (part.cacheWrite5mTokens() + part.cacheWrite1hTokens() > part.tokensIn()) {
            throw OfficiumException.badRequest("invalid_usage",
                    "Long-prompt cache writes cannot exceed the long-prompt input they are part of");
        }
    }

    /** Only {@code test} is the harness's to say; refine and work are read from the card's moves. */
    private static TimeConcept concept(String wire) {
        if (wire == null) {
            return null;
        }
        if (!TimeConcept.TEST.wire().equals(wire)) {
            throw OfficiumException.badRequest("invalid_usage",
                    "concept is test or absent: refine and work are read from the card's moves");
        }
        return TimeConcept.TEST;
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    /**
     * {@code attended}: whether a person had a window open while the session ran (card://JAVA-1047). {@code seq}
     * (card://JAVA-2603): the harness's monotonic number for this cumulative report; absent, the report replaces the
     * session's previous one as before.
     */
    public record UsageReport(String session, String machine, Boolean attended, List<UsageTrack> tracks, String kind,
            QuotaPart quota, StartPart start, Long seq) {
    }

    /** The first model call's context and tool surface (card://JAVA-1854); counts default to 0, tools may be absent. */
    public record StartPart(String clientVersion, String model, Long inputTokens, Long cacheReadTokens,
            Long cacheWrite5mTokens, Long cacheWrite1hTokens, List<ToolPart> tools) {
    }

    public record ToolPart(String server, int tools, long chars, int deferred) {
    }

    /** The account quota readings the session status line saw (card://JAVA-1845); utilizations are percents. */
    public record QuotaPart(List<QuotaPoint> readings) {
    }

    public record QuotaPoint(Instant at, Double fiveHour, Instant fiveHourResetsAt, Double sevenDay,
            Instant sevenDayResetsAt) {
    }

    public record UsageTrack(UUID projectId, String card, String subagent, String model, String effort,
            Instant startedAt,
            Instant endedAt, Long tokensIn, Long cachedTokensIn, Long reasoningTokens, Long tokensOut,
            String concept, Long cacheWrite5mTokens, Long cacheWrite1hTokens, LongPromptPart longPrompt,
            String provider, String usage, String serviceTier, Long longPromptAbove) {

        public UsageTrack(UUID projectId, String card, String subagent, String model, String effort, Instant startedAt,
                Instant endedAt, Long tokensIn, Long cachedTokensIn, Long reasoningTokens, Long tokensOut,
                String concept, Long cacheWrite5mTokens, Long cacheWrite1hTokens, LongPromptPart longPrompt,
                String provider, String usage) {
            this(projectId, card, subagent, model, effort, startedAt, endedAt, tokensIn, cachedTokensIn,
                    reasoningTokens, tokensOut, concept, cacheWrite5mTokens, cacheWrite1hTokens, longPrompt,
                    provider, usage, null, null);
        }
    }

    /** The part of a track spent by calls with a prompt over 100,000 tokens (card://JAVA-1844, contract §8.4). */
    public record LongPromptPart(Long tokensIn, Long cachedTokensIn, Long tokensOut, Long cacheWrite5mTokens,
            Long cacheWrite1hTokens) {
    }
}
