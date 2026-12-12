package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DocStars.Target;
import com.javadaba.contexts.officium.domain.DocSubscription;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Who watches which page or collection (JAVA-814). Every write is idempotent. */
public interface DocSubscriptionRepository {

    /** The subscriptions of {@code accountId} in the project, oldest first. */
    List<DocSubscription> list(UUID projectId, UUID accountId);

    /** {@code true} when this call made the subscription; a second one for the same target changes nothing. */
    boolean add(DocSubscription subscription);

    /** {@code true} when there was one to remove. */
    boolean remove(UUID projectId, UUID accountId, Target target);

    /** The accounts subscribed to a page, or to a collection by its node id. */
    Set<UUID> subscribers(UUID projectId, Target target);

    /** Erases the person's subscriptions in the project (they can no longer read it). */
    void forget(UUID projectId, UUID accountId);
}
