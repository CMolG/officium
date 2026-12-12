package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.HeartbeatPending;
import com.javadaba.contexts.officium.domain.HeartbeatToken;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.HeartbeatPendingRepository;
import com.javadaba.contexts.officium.domain.ports.HeartbeatTokenRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * JAVA-2177: how a machine gets its heartbeat token from an agent without any secret in the command
 * the agent runs. Any text an agent runs is an argument of the shell its tool starts, so a setup code
 * inside the command was readable from the process list. Reversed (the shape of RFC 8628): the
 * command is the same for everyone and holds nothing; the machine asks for a token that authorizes
 * nothing ({@link #pending}), writes it to its 0600 file and prints a pairing handle; the agent, signed
 * in as the account, approves the handle ({@link #approve}) and the token becomes one of its devices.
 */
@ApplicationScoped
public class HeartbeatPairing {

    static final int MAX_LIVE_PENDING = 200;
    static final Duration PENDING_TTL = Duration.ofMinutes(10);

    private final HeartbeatPendingRepository pending;
    private final HeartbeatTokenRepository tokens;
    private final HeartbeatService heartbeat;
    private final String publicApiUrl;
    private final Clock clock;

    @Inject
    public HeartbeatPairing(HeartbeatPendingRepository pending, HeartbeatTokenRepository tokens,
            HeartbeatService heartbeat,
            @ConfigProperty(name = "javadaba.officium.public-api-url", defaultValue = "https://javadaba.com/api") String publicApiUrl) {
        this(pending, tokens, heartbeat, publicApiUrl, Clock.systemUTC());
    }

    HeartbeatPairing(HeartbeatPendingRepository pending, HeartbeatTokenRepository tokens, HeartbeatService heartbeat,
            String publicApiUrl, Clock clock) {
        this.pending = pending;
        this.tokens = tokens;
        this.heartbeat = heartbeat;
        this.publicApiUrl = publicApiUrl.replaceAll("/+$", "");
        this.clock = clock;
    }

    /** The command an agent runs: constant, secret-free, equal for every account of one API base. */
    public String command() {
        return SetupCommand.pairing(publicApiUrl);
    }

    /**
     * {@code POST /heartbeat/tokens/pending}, anonymous and rate-limited by IP: a token that is no
     * device yet, and the handle that approves it. Ten minutes, and a cap on the rows alive at once.
     */
    public Pending pending(String machine) {
        Instant now = Instant.now(clock);
        pending.deleteExpired(now);
        if (pending.countLive(now) >= MAX_LIVE_PENDING) {
            throw new OfficiumException("too_many_pending", "Too many machines are waiting for approval: try again "
                    + "in a few minutes", 429);
        }
        String token = HeartbeatToken.PREFIX + randomHex() + randomHex();
        String pairing = HeartbeatPending.PREFIX + randomHex();
        pending.save(new HeartbeatPending(UUID.randomUUID(), HeartbeatToken.hash(token), HeartbeatToken.hash(pairing),
                HeartbeatService.machine(machine), now.plus(PENDING_TTL), now));
        return new Pending(token, pairing);
    }

    /**
     * The MCP's {@code heartbeat.approve}: the pending token of that handle becomes a device of the
     * account. The device cap is checked before the row is taken, so a full account keeps its pending
     * row; unknown, expired and already approved are one identical 401.
     */
    public Approved approve(UUID accountId, String pairing, UUID signInFamily) {
        Instant now = Instant.now(clock);
        if (pairing == null || !pairing.strip().startsWith(HeartbeatPending.PREFIX)) {
            throw invalidPairing();
        }
        heartbeat.makeRoomForADevice(accountId, now);
        HeartbeatPending taken = pending.take(HeartbeatToken.hash(pairing.strip()), now)
                .orElseThrow(HeartbeatPairing::invalidPairing);
        UUID id = UUID.randomUUID();
        tokens.save(new HeartbeatToken(id, accountId, taken.tokenHash(), taken.machine(), now, null, signInFamily));
        String name = taken.machine() == null ? "an unnamed machine" : taken.machine();
        return new Approved(id, taken.machine(), "Device " + name + " added: tell the user, who can revoke it under "
                + "Connect an agent. Only ever approve a handle the command you ran yourself just printed.");
    }

    private static String randomHex() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static OfficiumException invalidPairing() {
        return new OfficiumException("invalid_pairing", "This pairing handle is not valid: handles work once, for 10 "
                + "minutes. Run the command heartbeat.setup returns again and approve the handle it prints", 401);
    }

    /** The plain token goes to the machine's file and the handle to its stdout, once each. */
    public record Pending(String token, String pairing) {
    }

    public record Approved(UUID deviceId, String machine, String note) {
    }
}
