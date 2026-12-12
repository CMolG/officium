package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.HeartbeatCode;
import com.javadaba.contexts.officium.domain.HeartbeatToken;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.HeartbeatCodeRepository;
import com.javadaba.contexts.officium.domain.ports.HeartbeatTokenRepository;
import com.javadaba.contexts.officium.domain.ports.MachineReadinessRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * JAVA-186 (contract §4.2): liveness without model tokens. The harness's hooks beat with a heartbeat
 * token while an agent works, so a card stays lit -- and its time imputed -- through a long command
 * the model can't interrupt to report.
 *
 * <p>JAVA-675: one token per device, so a second machine never silences the first, and a machine gets
 * its own without the token passing through an agent: the MCP mints a one-time code
 * ({@link #setup}), and the command it answers trades the code for the token straight into a file.
 *
 * <p>JAVA-1425: a token or code the native app asks for carries its sign-in, and a code hands it to
 * the token it is redeemed into, so both end when the app signs out.
 */
@ApplicationScoped
public class HeartbeatService {

    /** Devices per account, bounded like agent windows (JAVA-561, CWE-770): a token costs only a free account. */
    static final int MAX_DEVICES = 20;
    /** Past the cap, the device seen longest ago makes room only when it has been silent this long. */
    static final Duration EVICTABLE_AFTER = Duration.ofHours(24);
    static final int MAX_LIVE_CODES = 5;
    static final Duration CODE_TTL = Duration.ofMinutes(10);
    /** A beat every few seconds stamps the last use once a minute, not on every beat. */
    static final Duration LAST_USE_RESOLUTION = Duration.ofMinutes(1);
    static final int MAX_MACHINE_LENGTH = 100;
    static final int MAX_CARDS = 50;
    static final int MAX_CARD_LENGTH = 64;
    static final int MAX_READY = 32;

    private final HeartbeatTokenRepository tokens;
    private final HeartbeatCodeRepository codes;
    private final AgentWorkService agentWork;
    private final String publicApiUrl;
    private final Clock clock;
    private final SpendCapService spendCaps;
    /** JAVA-2177: how an agent pairs a machine; a field, as the pairing needs this service back. */
    @Inject
    HeartbeatPairing pairing;
    /** JAVA-2188: a beat keeps the units its machine leases (a field: the constructors are called positionally). */
    @Inject
    UnitLeaseService leases;
    /** card://JAVA-2626: a beat that names its slot's unit lights it when it is leased there (a field, like the rest). */
    @Inject
    LeasedUnitLight light;
    /** JAVA-1839: what each machine reports ready on its beat (a field, like {@link #leases}). */
    @Inject
    MachineReadinessRepository readiness;

    @Inject
    public HeartbeatService(HeartbeatTokenRepository tokens, HeartbeatCodeRepository codes, AgentWorkService agentWork,
            @ConfigProperty(name = "javadaba.officium.public-api-url", defaultValue = "https://javadaba.com/api") String publicApiUrl,
            SpendCapService spendCaps) {
        this(tokens, codes, agentWork, publicApiUrl, Clock.systemUTC(), spendCaps);
    }

    HeartbeatService(HeartbeatTokenRepository tokens, HeartbeatCodeRepository codes, AgentWorkService agentWork,
            String publicApiUrl, Clock clock) {
        this(tokens, codes, agentWork, publicApiUrl, clock, null);
    }

    HeartbeatService(HeartbeatTokenRepository tokens, HeartbeatCodeRepository codes, AgentWorkService agentWork,
            String publicApiUrl, Clock clock, SpendCapService spendCaps) {
        this.spendCaps = spendCaps;
        this.tokens = tokens;
        this.codes = codes;
        this.agentWork = agentWork;
        this.publicApiUrl = publicApiUrl.replaceAll("/+$", "");
        this.clock = clock;
    }

    /**
     * @param model  the model the agent runs on, as its transcript says (JAVA-584); null keeps the last
     * @param effort the effort it runs at; null keeps the last
     * @param cards  JAVA-1811: the cards the beating client session lit, at most 50 of 64 characters (cut, not
     *               refused); null renews every card of the machine, empty renews none
     * @return the keys of the cards the beat kept alive; empty when the machine is working none.
     */
    public List<String> beat(String token, String machine, String text, String model, String effort,
            List<String> cards) {
        return beat(token, machine, text, model, effort, null, cards);
    }

    /** {@link #beat} with the harness revision (JAVA-2193): hex of at most 128 characters, dropped when it is not. */
    public List<String> beat(String token, String machine, String text, String model, String effort,
            String harness, List<String> cards) {
        UUID accountId = accountFor(token);
        if (machine == null || machine.isBlank()) {
            throw OfficiumException.badRequest("machine_required",
                    "Say which machine beats: the same name the agent passes as `machine`");
        }
        cards = light == null ? cards : light.prepare(accountId, machine, cards(cards), null);
        if (leases != null) {
            leases.renew(machine);
        }
        return agentWork.beat(accountId, machine.strip(), text, label(model, 100), label(effort, 20),
                revision(harness), cards(cards))
                .stream().map(AgentWorkBoard.Beaten::cardKey).toList();
    }

    /** One stop order the beat's answer carries (card://JAVA-2157): the session on {@code card} ends. */
    public record Order(String card, String command, String reason, double spent, double cap, String unit) {
    }

    /** The beat's whole answer: the cards kept alive, the stop orders among them, and whether the hook should
     *  report its usage mid-run (true while any caps are in force for a card it lit). */
    public record Beat(List<String> cards, List<Order> orders, boolean report) {
    }

    /** {@link #beat} plus the spend cap's orders for the cards it lit. No cap service, or no open stop, is an
     *  empty list and {@code report:false}: a project with no setting sees the answer it always got. */
    public Beat beatWithOrders(String token, String machine, String text, String model, String effort,
            List<String> cards) {
        return beatWithOrders(token, machine, text, model, effort, null, cards);
    }

    /** {@link #beatWithOrders} with the harness revision (JAVA-2193). */
    public Beat beatWithOrders(String token, String machine, String text, String model, String effort,
            String harness, List<String> cards) {
        return beatWithOrders(token, machine, text, model, effort, harness, null, cards);
    }

    /**
     * {@link #beatWithOrders} with the capabilities the machine reports ready (JAVA-1839): null keeps the last report,
     * a list replaces it. At most 32 ids of the atom-id shape; the rest are cut, never refused, like the cards.
     */
    public Beat beatWithOrders(String token, String machine, String text, String model, String effort,
            String harness, List<String> capabilities, List<String> cards) {
        return beatWithOrders(token, machine, text, model, effort, harness, capabilities, cards, null);
    }

    /** {@link #beatWithOrders} that first lights {@code start}, the slot's unit, when it is leased to the machine. */
    public Beat beatWithOrders(String token, String machine, String text, String model, String effort,
            String harness, List<String> capabilities, List<String> cards, String start) {
        UUID accountId = accountFor(token);
        if (machine == null || machine.isBlank()) {
            throw OfficiumException.badRequest("machine_required",
                    "Say which machine beats: the same name the agent passes as `machine`");
        }
        cards = light == null ? cards : light.prepare(accountId, machine, cards(cards), start);
        if (leases != null) {
            leases.renew(machine);
        }
        if (capabilities != null && readiness != null) {
            readiness.record(accountId, machine.strip(), readyIds(capabilities), Instant.now(clock));
        }
        var beaten = agentWork.beat(accountId, machine.strip(), text, label(model, 100), label(effort, 20),
                revision(harness), cards(cards));
        List<String> keys = beaten.stream().map(AgentWorkBoard.Beaten::cardKey).toList();
        if (spendCaps == null || beaten.isEmpty()) {
            return new Beat(keys, List.of(), false);
        }
        var byId = new java.util.HashMap<UUID, String>();
        beaten.forEach(hit -> byId.put(hit.cardId(), hit.cardKey()));
        List<Order> orders = spendCaps.ordersFor(List.copyOf(byId.keySet())).stream()
                .map(stop -> new Order(byId.get(stop.cardId()), "stop", "spend-cap", stop.spent(), stop.cap(),
                        stop.unit().wire()))
                .toList();
        return new Beat(keys, orders, spendCaps.anyCapIn(beaten.stream().map(AgentWorkBoard.Beaten::projectId)
                .distinct().toList()));
    }

    /** JAVA-1811: the cards the client session lit, or null from a client that cannot say. Cut rather than
     *  refused, like {@link #label}: a beat that failed would leave the card dark (CWE-770). */
    private static List<String> cards(List<String> cards) {
        return cards == null
                ? null
                : cards.stream().filter(c -> c != null && !c.isBlank()).limit(MAX_CARDS)
                        .map(c -> label(c, MAX_CARD_LENGTH)).toList();
    }

    /** The ids a machine reports ready: atom-id shaped, at most {@link #MAX_READY}, the rest dropped. */
    private static Set<String> readyIds(List<String> ids) {
        return ids.stream().filter(id -> id != null && id.strip().matches("[a-z0-9][a-z0-9.-]{0,63}"))
                .map(String::strip).limit(MAX_READY).collect(Collectors.toUnmodifiableSet());
    }

    /** What a machine last reported ready, or null when it never did (nothing is filtered then). */
    public Set<String> readyOf(UUID accountId, String machine) {
        return readiness == null || machine == null || machine.isBlank()
                ? null
                : readiness.find(accountId, machine.strip()).orElse(null);
    }

    /** The harness revision, or null when it is not hex of at most 128 characters: dropped, never refused. */
    private static String revision(String value) {
        return value != null && value.strip().matches("[0-9a-fA-F]{1,128}") ? value.strip() : null;
    }

    /** A short label from the harness, or null when blank; cut rather than refused, since a beat that
     *  failed over a label would leave the card dark. */
    private static String label(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        return stripped.length() > max ? stripped.substring(0, max) : stripped;
    }

    /** A device's name as it will be shown on the web: no control characters, cut, null when blank. */
    static String machine(String value) {
        return label(value == null ? null : value.replaceAll("\\p{Cntrl}", ""), MAX_MACHINE_LENGTH);
    }

    public HeartbeatPairing pairing() {
        return pairing;
    }

    /** The account a heartbeat token belongs to; the harness's session report (JAVA-245) signs with it too. */
    public UUID accountFor(String token) {
        Instant now = Instant.now(clock);
        return (token == null || !token.startsWith(HeartbeatToken.PREFIX)
                ? Optional.<UUID>empty()
                : tokens.accountForTokenHash(HeartbeatToken.hash(token), now, now.minus(LAST_USE_RESOLUTION)))
                .orElseThrow(() -> new OfficiumException("invalid_token",
                        "This token keeps nothing alive: it is unknown or was revoked. Create a new one in "
                                + "Officium, under Connect an agent.",
                        401));
    }

    /** The account's devices, the one used most recently first. Never a token. */
    public List<Device> devices(UUID accountId) {
        return tokens.list(accountId).stream().map(Device::of).toList();
    }

    /** A new token for a new device of the account; the others keep working. The plain token is in
     *  this answer and nowhere else. */
    public IssuedToken issue(UUID accountId, String machine) {
        return issue(accountId, machine, null);
    }

    /** @param signInFamily the native app's sign-in asking for it, which it ends with; null from the web */
    public IssuedToken issue(UUID accountId, String machine, UUID signInFamily) {
        Instant now = Instant.now(clock);
        makeRoomForADevice(accountId, now);
        return save(accountId, machine(machine), now, signInFamily);
    }

    /** Stops that one device; 404 for an id that is not one of the account's. */
    public void revoke(UUID accountId, UUID deviceId) {
        if (deviceId == null || !tokens.delete(accountId, deviceId)) {
            throw OfficiumException.notFound("device_not_found", "No device of yours has that id");
        }
    }

    /**
     * What the signed-in web app shows a person to paste into an interactive terminal: a one-time code
     * inside the command that trades it for a token. It buys one device, once, for ten minutes. An
     * agent never gets one (JAVA-2177): its command text is a process argument, so the MCP pairs
     * instead, see {@link HeartbeatPairing}.
     *
     * @param signInFamily the native app's sign-in asking for it, handed to the token it buys
     */
    public Setup setup(UUID accountId, UUID signInFamily) {
        return setup(accountId, signInFamily, publicApiUrl);
    }

    Setup setup(UUID accountId, UUID signInFamily, String apiBase) {
        Instant now = Instant.now(clock);
        codes.deleteExpired(now);
        if (codes.countLive(accountId, now) >= MAX_LIVE_CODES) {
            throw new OfficiumException("too_many_codes", "This account already has " + MAX_LIVE_CODES
                    + " setup codes waiting: run one of their commands, or wait ten minutes for them to lapse", 429);
        }
        String code = HeartbeatCode.PREFIX + randomHex();
        Instant expiresAt = now.plus(CODE_TTL);
        codes.save(new HeartbeatCode(UUID.randomUUID(), accountId, HeartbeatToken.hash(code), expiresAt, null, now,
                signInFamily));
        return new Setup(expiresAt, SetupCommand.of(apiBase.replaceAll("/+$", ""), code));
    }

    /**
     * {@code POST /heartbeat/tokens/redeem}: anonymous, rate-limited by IP. A code works once and for
     * ten minutes; every failure is the same 401, never saying whether it was unknown, spent or
     * expired. The device cap is checked before the code is spent, so a full account keeps its code.
     * The token inherits the code's sign-in, which the caller checks is still on (JAVA-1425).
     */
    public Redeemed redeem(String code, String machine) {
        Instant now = Instant.now(clock);
        HeartbeatCode found = (code == null || !code.strip().startsWith(HeartbeatCode.PREFIX)
                ? Optional.<HeartbeatCode>empty()
                : codes.findByCodeHash(HeartbeatToken.hash(code.strip())))
                .filter(candidate -> candidate.redeemableAt(now))
                .orElseThrow(HeartbeatService::invalidCode);
        makeRoomForADevice(found.accountId(), now);
        if (!codes.consume(found.id(), now)) {
            throw invalidCode();
        }
        return new Redeemed(save(found.accountId(), machine(machine), now, found.signInFamily()),
                found.signInFamily());
    }

    private IssuedToken save(UUID accountId, String machine, Instant now, UUID signInFamily) {
        String token = HeartbeatToken.PREFIX + randomHex() + randomHex();
        UUID id = UUID.randomUUID();
        tokens.save(new HeartbeatToken(id, accountId, HeartbeatToken.hash(token), machine, now, null, signInFamily));
        return new IssuedToken(id, machine, token, now);
    }

    void makeRoomForADevice(UUID accountId, Instant now) {
        List<HeartbeatToken> mine = tokens.list(accountId);
        if (mine.size() < MAX_DEVICES) {
            return;
        }
        HeartbeatToken quietest = mine.stream().min(Comparator.comparing(HeartbeatToken::lastSeen)).orElseThrow();
        if (quietest.lastSeen().isAfter(now.minus(EVICTABLE_AFTER))) {
            throw new OfficiumException("too_many_devices", "This account already has " + MAX_DEVICES
                    + " devices that beat in the last day: revoke one under Connect an agent before adding another",
                    429);
        }
        tokens.delete(accountId, quietest.id());
    }

    /** 32 hex characters per call, from a UUID drawn now, as ChangelogService does: nothing random
     *  frozen into a native image (invariant 8). */
    private static String randomHex() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static OfficiumException invalidCode() {
        return new OfficiumException("invalid_code",
                "This setup code is not valid: codes work once, for 10 minutes. Ask Officium's MCP for a new one "
                        + "(heartbeat.setup)",
                401);
    }

    public record Device(UUID id, String machine, Instant createdAt, Instant lastUsedAt) {

        static Device of(HeartbeatToken token) {
            return new Device(token.id(), token.machine(), token.createdAt(), token.lastUsedAt());
        }
    }

    public record IssuedToken(UUID id, String machine, String token, Instant createdAt) {
    }

    /** A redeemed code's token, and the sign-in it inherited (never sent to the machine). */
    public record Redeemed(IssuedToken token, UUID signInFamily) {
    }

    /** The code is inside {@code command} and nowhere else in the answer. */
    public record Setup(Instant expiresAt, String command) {
    }
}
