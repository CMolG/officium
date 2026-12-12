package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ports.ProjectSharingRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

/**
 * The live work as its reader sees it (JAVA-1929): a viewer of a project that hides who works its cards reads the
 * sessions without the agent's name or machine, and the same on the cross-project board.
 */
@ApplicationScoped
public class SharedWork {

    private final AgentWorkService work;
    private final ProjectAccessGuard guard;
    private final ProjectSharingRepository sharing;

    public SharedWork(AgentWorkService work, ProjectAccessGuard guard, ProjectSharingRepository sharing) {
        this.work = work;
        this.guard = guard;
        this.sharing = sharing;
    }

    public List<AgentWorkView> active(UUID accountId, UUID projectId) {
        return seen(accountId, projectId, work.active(accountId, projectId));
    }

    public List<AgentWorkService.ProjectWorkView> activeEverywhere(UUID accountId) {
        return work.activeEverywhere(accountId).stream()
                .map(p -> new AgentWorkService.ProjectWorkView(p.project(), p.items().stream()
                        .map(item -> new AgentWorkService.WorkingCardView(
                                seen(accountId, p.project().id(), List.of(item.work())).get(0), item.card()))
                        .toList()))
                .toList();
    }

    private List<AgentWorkView> seen(UUID accountId, UUID projectId, List<AgentWorkView> live) {
        return CardSharing.hidesFrom(guard.requireAccess(projectId, accountId).role(), projectId, sharing)
                ? live.stream().map(CardSharing::nameless).toList()
                : live;
    }
}
