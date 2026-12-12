package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DevicePresence;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ports.PresenceRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * JAVA-1144: is the person looking at Officium right now? The web beats per tab (JAVA-1148) and an
 * agent reads the answer per device before it summons them. A tab is open while its last beat is under
 * {@link #OPEN_WINDOW} old and it has not closed, which is final; the web beats every 60 s, so one
 * missed beat does not close it. A device is open while any of its tabs is.
 */
@ApplicationScoped
public class PresenceService {

    static final Duration OPEN_WINDOW = Duration.ofSeconds(150);
    static final Duration RETENTION = Duration.ofDays(30);
    /** Tab rows kept per account (CWE-770): a client minting ids costs only the oldest rows. */
    static final int MAX_TABS = 50;
    static final int MAX_LABEL_LENGTH = 60;

    private final PresenceRepository presence;
    private final Clock clock;

    @Inject
    public PresenceService(PresenceRepository presence) {
        this(presence, Clock.systemUTC());
    }

    PresenceService(PresenceRepository presence, Clock clock) {
        this.presence = presence;
        this.clock = clock;
    }

    /** {@code tabId} null is a client that predates tabs: its one tab is the device. */
    public void beat(UUID accountId, UUID deviceId, UUID tabId, boolean visible, boolean focused, String label) {
        if (deviceId == null) {
            throw OfficiumException.badRequest("device_required", "A beat names its device with a UUID");
        }
        Instant now = Instant.now(clock);
        presence.beat(accountId, deviceId, tabOf(deviceId, tabId), label(label), visible, focused, now);
        presence.prune(accountId, now.minus(RETENTION), now.minus(OPEN_WINDOW), MAX_TABS);
    }

    public void close(UUID accountId, UUID deviceId, UUID tabId) {
        if (deviceId == null) {
            throw OfficiumException.badRequest("device_required", "A close beat names its device with a UUID");
        }
        presence.close(accountId, deviceId, tabOf(deviceId, tabId), Instant.now(clock));
    }

    private static UUID tabOf(UUID deviceId, UUID tabId) {
        return tabId == null ? deviceId : tabId;
    }

    /** The account's presence across its devices; {@code open} when any device is. */
    public Presence read(UUID accountId) {
        Instant now = Instant.now(clock);
        List<Device> devices = presence.list(accountId).stream()
                .collect(Collectors.groupingBy(DevicePresence::deviceId)).values().stream()
                .map(tabs -> Device.of(tabs, now)).sorted(Comparator.comparing(Device::lastSeenAt).reversed())
                .toList();
        List<Device> open = devices.stream().filter(Device::open).toList();
        return new Presence(!open.isEmpty(), open.stream().anyMatch(Device::visible),
                open.stream().anyMatch(Device::focused),
                devices.stream().map(Device::lastSeenAt).findFirst().orElse(null), devices);
    }

    private static boolean isOpen(DevicePresence tab, Instant now) {
        return tab.closedAt() == null && tab.lastSeenAt().isAfter(now.minus(OPEN_WINDOW));
    }

    /** A coarse label (browser and OS family), cut and stripped of control characters; null when blank. */
    private static String label(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.replaceAll("\\p{Cntrl}", "").strip();
        if (clean.isEmpty()) {
            return null;
        }
        return clean.length() > MAX_LABEL_LENGTH ? clean.substring(0, MAX_LABEL_LENGTH) : clean;
    }

    /** {@code visible} and {@code focused} count open devices only: a closed tab is neither. */
    public record Presence(boolean open, boolean visible, boolean focused, Instant lastSeenAt, List<Device> devices) {
    }

    public record Device(UUID deviceId, String label, boolean open, boolean visible, boolean focused,
            Instant firstSeenAt, Instant lastSeenAt) {

        /** A device is open while any of its tabs is; visible and focused when any open tab is. */
        static Device of(List<DevicePresence> tabs, Instant now) {
            List<DevicePresence> open = tabs.stream().filter(t -> isOpen(t, now)).toList();
            DevicePresence newest = tabs.stream().max(Comparator.comparing(DevicePresence::lastSeenAt)).orElseThrow();
            return new Device(newest.deviceId(), newest.label(), !open.isEmpty(),
                    open.stream().anyMatch(DevicePresence::visible), open.stream().anyMatch(DevicePresence::focused),
                    tabs.stream().map(DevicePresence::firstSeenAt).min(Comparator.naturalOrder()).orElseThrow(),
                    newest.lastSeenAt());
        }
    }
}
