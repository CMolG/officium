package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocStars;
import com.javadaba.contexts.officium.domain.DocStars.Target;
import com.javadaba.contexts.officium.domain.DocSubscription;
import com.javadaba.contexts.officium.domain.DocSubscription.Reason;
import com.javadaba.contexts.officium.domain.ports.DocSubscriptionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A person's subscriptions to documentation pages and collections (JAVA-814): the pages they want to hear about
 * in their inbox. Any member (a viewer too) subscribes for themselves; nobody sees another person's. Every
 * write is idempotent, and commenting subscribes the commenter automatically ({@link Reason#COMMENT}).
 *
 * <p>A subscription is listed only while its page can be read by the caller, like a star: one on a trashed
 * page stays hidden until it is restored.
 */
@ApplicationScoped
public class DocSubscriptionService {

    private final DocSubscriptionRepository subscriptions;
    private final DocStarService targets;
    private final ProjectAccessGuard guard;
    private final Clock clock;

    @Inject
    public DocSubscriptionService(DocSubscriptionRepository subscriptions, DocStarService targets,
            ProjectAccessGuard guard) {
        this(subscriptions, targets, guard, Clock.systemUTC());
    }

    DocSubscriptionService(DocSubscriptionRepository subscriptions, DocStarService targets, ProjectAccessGuard guard,
            Clock clock) {
        this.subscriptions = subscriptions;
        this.targets = targets;
        this.guard = guard;
        this.clock = clock;
    }

    /** {@code created} tells REST to answer 201: this write made the subscription. */
    public record Subscribed(DocSubscriptionView subscription, boolean created) {
    }

    public List<DocSubscriptionView> list(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        List<DocSubscription> mine = subscriptions.list(projectId, accountId);
        Map<Target, DocStarView> described = targets.describe(accountId, projectId,
                mine.stream().map(DocSubscription::target).toList());
        return mine.stream().filter(sub -> described.containsKey(sub.target()))
                .map(sub -> view(sub, described.get(sub.target()))).toList();
    }

    public Subscribed subscribe(UUID accountId, UUID projectId, String path, String kind) {
        guard.requireAccess(projectId, accountId);
        Target target = targets.targetOf(accountId, projectId, path, DocStars.Kind.fromWire(kind));
        DocSubscription wanted = new DocSubscription(projectId, accountId, target, Reason.MANUAL,
                Instant.now(clock));
        boolean created = subscriptions.add(wanted);
        DocSubscription kept = subscriptions.list(projectId, accountId).stream()
                .filter(sub -> sub.target().equals(target)).findFirst().orElse(wanted);
        return new Subscribed(view(kept, targets.describe(accountId, projectId, List.of(target)).get(target)),
                created);
    }

    /** {@code false} when there was none. Idempotent. */
    public boolean unsubscribe(UUID accountId, UUID projectId, String path, String kind) {
        guard.requireAccess(projectId, accountId);
        Target target = targets.targetOf(accountId, projectId, path, DocStars.Kind.fromWire(kind));
        return subscriptions.remove(projectId, accountId, target);
    }

    /** Subscribes without asking; a subscription that already exists keeps its reason. */
    void follow(UUID projectId, UUID accountId, UUID pageId, Reason reason) {
        subscriptions.add(new DocSubscription(projectId, accountId, Target.page(pageId), reason, Instant.now(clock)));
    }

    private static DocSubscriptionView view(DocSubscription sub, DocStarView described) {
        return new DocSubscriptionView(described.kind(), described.path(), described.name(), sub.reason().wire(),
                sub.createdAt());
    }
}
