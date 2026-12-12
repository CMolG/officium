package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.SessionStart;
import com.javadaba.contexts.officium.domain.StartAlarm;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** card://JAVA-1854: the start contexts of sessions and the alarms raised on them. */
public interface StartContextRepository {

    /** Stores the start, replacing an earlier report of the same (project, session): a repeated Stop never counts twice. */
    void upsert(SessionStart start);

    /** The key's starts with {@code startedAt} inside {@code [from, to)}, newest first, at most {@code limit}. A null machine or kind means any. */
    List<SessionStart> list(UUID projectId, String machine, String kind, Instant from, Instant to, int limit);

    void insertAlarm(StartAlarm alarm);

    /** The key's newest alarm, if it ever raised one. */
    Optional<StartAlarm> lastAlarm(UUID projectId, String machine, String kind);

    /** The project's alarms with {@code raisedAt} inside {@code [from, to)}, newest first. A null machine or kind means any. */
    List<StartAlarm> alarms(UUID projectId, String machine, String kind, Instant from, Instant to);
}
