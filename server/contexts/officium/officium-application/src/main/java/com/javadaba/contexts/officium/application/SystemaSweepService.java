package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.SystemaBranch;
import com.javadaba.contexts.officium.domain.SystemaSweepRequest;
import com.javadaba.contexts.officium.domain.ports.SystemaRepository;
import com.javadaba.contexts.officium.domain.ports.SystemaSweepRequests;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The Run sweep button's lifecycle (card://JAVA-1615): an editor asks for a sweep of an OPEN control branch, Officium
 * keeps ONE pending request per branch and hands it to the autoloop that owns the branch or to an agent window; with
 * neither online the click is refused and says what to run by hand. See {@link SweepOrders} for the handoff.
 */
@ApplicationScoped
public class SystemaSweepService {

    static final String COMMAND = "node .harness/skills/systema/scripts/systema.mjs sweep";

    /** A request as the board reads it; {@code state} is queued, running, done or failed. */
    public record SweepRequestView(UUID id, String branch, String state, String runnerKind, String requestedBy,
            Instant requestedAt, Instant startedAt, Instant finishedAt, String failureReason, UUID sweepId) {

        static SweepRequestView of(SystemaSweepRequest r) {
            return new SweepRequestView(r.id(), r.branch(), r.state().name().toLowerCase(Locale.ROOT),
                    r.runnerKind() == null ? null : r.runnerKind().name().toLowerCase(Locale.ROOT), r.requestedBy(),
                    r.requestedAt(), r.startedAt(), r.finishedAt(), r.failureReason(), r.sweepId());
        }
    }

    /** Who could run a sweep: the branches an online autoloop is on, and how many agent windows wait. */
    public record Availability(List<String> loopBranches, int windows, String command) {
    }

    public record Listing(List<SweepRequestView> requests, Availability availability) {
    }

    private final SystemaSweepRequests requests;
    private final SystemaRepository systema;
    private final ProjectAccessGuard guard;
    private final SweepRunners runners;
    private final SweepOrders orders;
    private final Clock clock;

    @Inject
    public SystemaSweepService(SystemaSweepRequests requests, SystemaRepository systema, ProjectAccessGuard guard,
            SweepRunners runners, SweepOrders orders) {
        this(requests, systema, guard, runners, orders, Clock.systemUTC());
    }

    SystemaSweepService(SystemaSweepRequests requests, SystemaRepository systema, ProjectAccessGuard guard,
            SweepRunners runners, SweepOrders orders, Clock clock) {
        this.requests = requests;
        this.systema = systema;
        this.guard = guard;
        this.runners = runners;
        this.orders = orders;
        this.clock = clock;
    }

    public SweepRequestView request(UUID accountId, UUID projectId, String branch, Actor actor) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        if (branch == null || branch.isBlank()) {
            throw OfficiumException.badRequest("branch_required", "branch is required");
        }
        SystemaBranch row = systema.findBranch(projectId, branch.strip()).orElseThrow(
                () -> OfficiumException.notFound("branch_not_found", "No Systema branch named " + branch.strip()));
        if (row.status() != SystemaBranch.Status.OPEN) {
            throw OfficiumException.conflict("branch_not_open", "Branch " + row.name() + " is not open");
        }
        Instant now = Instant.now(clock);
        orders.settle(projectId, now);
        boolean pending = requests.pending(projectId).stream().anyMatch(r -> r.branch().equals(row.name()));
        if (!pending && !runners.owned(projectId, row.name(), now) && runners.windows(projectId, now) == 0) {
            throw OfficiumException.conflict("nobody_online",
                    "No autoloop or agent window is online. Run: " + COMMAND + " --branch " + row.name());
        }
        return SweepRequestView.of(requests.enqueue(projectId, row.name(), actor.name(), now));
    }

    public Listing list(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        Instant now = Instant.now(clock);
        orders.settle(projectId, now);
        return new Listing(requests.latestPerBranch(projectId).stream().map(SweepRequestView::of).toList(),
                new Availability(runners.loopBranches(projectId, now), runners.windows(projectId, now), COMMAND));
    }

    /** A window that could not run the sweep says so; ends the request with the reason. */
    public boolean fail(UUID accountId, UUID projectId, UUID requestId, String reason) {
        guard.requireAtLeast(projectId, accountId, Role.EDITOR);
        return requests.fail(projectId, requestId, reason, Instant.now(clock));
    }

    /** A repeat of the same accepted verdict is safe even if a newer request has already run. */
    void recordVerdict(UUID projectId, String branch, UUID requestId, SystemaSweepRequests.Verdict verdict) {
        if (requests.recordVerdict(projectId, branch, requestId, verdict, Instant.now(clock))) {
            return;
        }
        boolean recorded = requests.find(projectId, requestId)
                .filter(r -> r.branch().equals(branch) && r.state() == SystemaSweepRequest.State.DONE
                        && verdict.sweepId().equals(r.sweepId()))
                .isPresent();
        if (!recorded) {
            throw OfficiumException.conflict("sweep_request_inactive",
                    "The sweep request is no longer pending for this branch. Request another sweep if needed.");
        }
    }

    /** The verdict of the branch's sweep was recorded: its pending request is done. */
    public void complete(UUID projectId, String branch, UUID sweepId) {
        requests.complete(projectId, branch, sweepId, Instant.now(clock));
    }
}
