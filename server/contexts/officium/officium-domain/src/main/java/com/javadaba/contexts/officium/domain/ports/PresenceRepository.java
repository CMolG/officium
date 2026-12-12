package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DevicePresence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One row per (account, device, tab) with the tab's last report (JAVA-1144, JAVA-1148). */
public interface PresenceRepository {

    /** Records a beat; keeps the tab's first-seen time. A tab that has closed stays closed: a late beat changes nothing. */
    void beat(UUID accountId, UUID deviceId, UUID tabId, String label, boolean visible, boolean focused, Instant at);

    /** Marks the tab closed, for good; a tab the account never reported is left alone. */
    void close(UUID accountId, UUID deviceId, UUID tabId, Instant at);

    List<DevicePresence> list(UUID accountId);

    /**
     * Drops what was last seen before {@code unseenBefore}, the tabs closed before {@code closedBefore}
     * while another tab of their device was seen later, then all but the {@code keep} seen most recently.
     */
    void prune(UUID accountId, Instant unseenBefore, Instant closedBefore, int keep);
}
