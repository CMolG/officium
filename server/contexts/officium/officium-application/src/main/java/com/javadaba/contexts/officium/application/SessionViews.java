package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.QueuedCard;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The read models of the agent windows (JAVA-1615: moved out of SessionQueueService, over its size bar). */
public final class SessionViews {
    private SessionViews() {
    }

    /** In the order the board lists them: the one waiting on its person first. */
    public enum SessionState {
        BLOCKED, WORKING, IDLE, OFFLINE;

        public String wire() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** {@code state} is {@code blocked}, {@code working}, {@code idle} or {@code offline};
     *  {@code blockedReason} is set only while blocked; {@code telemetry} is null until the window's
     *  status line reports. */
    public record SessionView(String sessionId, String label, String machine, String state,
            Instant registeredAt, Instant lastSeenAt, CurrentCardView currentCard, String blockedReason,
            int cardsWorked, List<QueuedCardView> queue, WindowTelemetry telemetry) {
    }

    public record CurrentCardView(UUID cardId, String cardKey, UUID projectId, Instant deliveredAt) {
        static CurrentCardView of(Presence.Current current) {
            return new CurrentCardView(current.cardId(), current.cardKey(), current.projectId(), current.deliveredAt());
        }
    }

    public record QueuedCardView(UUID cardId, String cardKey, UUID projectId, String sessionId, long position,
            Instant queuedAt, boolean delivered) {
        static QueuedCardView of(QueuedCard entry) {
            return new QueuedCardView(entry.cardId(), entry.cardKey(), entry.projectId(), entry.sessionId(),
                    entry.position(), entry.queuedAt(), entry.deliveredAt() != null);
        }
    }
}
