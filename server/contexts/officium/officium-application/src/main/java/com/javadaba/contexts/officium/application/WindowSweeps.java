package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The agent-window side of a Systema sweep (card://JAVA-1615): what a waiter that sent {@code accepts=systema-sweep}
 * is handed after no card came, and its confirmation. The window names the project it works on, because a window
 * belongs to an account, not to a project. {@link SessionQueueService} only calls in here.
 */
@ApplicationScoped
public class WindowSweeps {

    /** A sweep a window is told to run; the branch is the database row's, never text from the board. */
    public record WindowSweep(UUID requestId, String branch, UUID projectId) {
    }

    private final SweepOrders orders;
    private final ProjectAccessGuard guard;

    @Inject
    public WindowSweeps(SweepOrders orders, ProjectAccessGuard guard) {
        this.orders = orders;
        this.guard = guard;
    }

    /** The sweep to hand this window, empty when it did not ask, is no editor of the project, or none is queued. */
    public Optional<WindowSweep> next(UUID accountId, UUID projectId, String session, List<String> accepts,
            Instant now) {
        if (projectId == null || accepts == null || !accepts.contains(SweepOrders.WINDOW_CAPABILITY)) {
            return Optional.empty();
        }
        try {
            guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        } catch (OfficiumException notAnEditor) {
            return Optional.empty();
        }
        return orders.forWindow(projectId, session, now)
                .map(s -> new WindowSweep(s.requestId(), s.branch(), projectId));
    }

    /** The waiter's answer when no card came: the sweep to run, else nothing. */
    SessionQueueService.Next answer(UUID accountId, UUID projectId, String session, List<String> accepts,
            Instant now) {
        return next(accountId, projectId, session, accepts, now)
                .map(found -> new SessionQueueService.Next(null, false, found))
                .orElse(SessionQueueService.Next.NOTHING);
    }

    /** The window printed the sweep: it runs it now. Another window or the clock may have taken it first. */
    public void confirm(UUID accountId, UUID projectId, String session, UUID requestId, Instant now) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        if (requestId == null || !orders.confirm(projectId, session, requestId, now)) {
            throw OfficiumException.notFound("delivery_not_found",
                    "This window holds no such sweep: it was taken by another runner, or is gone");
        }
    }
}
