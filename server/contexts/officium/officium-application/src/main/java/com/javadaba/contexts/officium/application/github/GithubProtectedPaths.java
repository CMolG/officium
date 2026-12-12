package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.application.ProtectedPathsService;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.PathHold;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.List;

/**
 * The Cloud reader of protected paths (JAVA-2159): a push to a card's branch reports the files its commits touched
 * to {@link ProtectedPathsService}, which is the one judge. The union of every commit's added, modified and removed
 * paths errs toward the person: a file changed and reverted inside the push still counts.
 *
 * <p>A push whose commit list cannot be trusted to be the whole diff is reported as truncated, which the service
 * treats as a hit on every entry: a forced push (history was rewritten) and a push at GitHub's commit cap.
 */
@ApplicationScoped
public class GithubProtectedPaths {

    /** GitHub's push payload carries at most this many commits (its webhook documentation, "push" event). */
    static final int PUSH_COMMIT_LIMIT = 2048;

    private final ProtectedPathsService service;

    @Inject
    public GithubProtectedPaths(ProtectedPathsService service) {
        this.service = service;
    }

    public void observe(Collection<Card> carried, GithubEvents.Push push, Actor actor) {
        if (carried.isEmpty()) {
            return;
        }
        List<String> changed = push.commits().stream().flatMap(commit -> commit.paths().stream()).distinct().toList();
        boolean truncated = push.forced() || push.commits().size() >= PUSH_COMMIT_LIMIT;
        carried.forEach(card -> service.observe(card, changed, truncated, PathHold.Source.WEBHOOK, push.after(),
                actor));
    }
}
