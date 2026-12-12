package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ActivityEntry;
import com.javadaba.contexts.officium.domain.Page;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.ActivityRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class ActivityService {

    static final String RESTRICTED_SUMMARY = "Restricted security card updated";

    private final ActivityRepository activity;
    private final ProjectAccessGuard guard;
    private final CardRepository cards;
    private final CardViewAssembler viewAssembler;

    @Inject
    public ActivityService(ActivityRepository activity, ProjectAccessGuard guard, CardRepository cards,
            CardViewAssembler viewAssembler) {
        this.activity = activity;
        this.guard = guard;
        this.cards = cards;
        this.viewAssembler = viewAssembler;
    }

    public Page<ActivityView> list(UUID accountId, UUID projectId, UUID cardId, String cursor, int limit) {
        Role role = guard.requireAtLeast(projectId, accountId, Role.VIEWER).role();
        Page<ActivityEntry> page = activity.list(projectId, cardId, cursor, limit <= 0 ? 50 : limit);
        Map<UUID, Boolean> hidden = new HashMap<>();
        return new Page<>(page.items().stream().map(entry -> seenBy(role, projectId, entry, hidden)).toList(),
                page.nextCursor());
    }

    /** A viewer reads no text of a restricted security card, and its history carries the title (card://JAVA-871). */
    private ActivityView seenBy(Role role, UUID projectId, ActivityEntry entry, Map<UUID, Boolean> hidden) {
        ActivityView view = ActivityView.of(entry);
        if (viewAssembler.hidesPeopleFrom(role, projectId)) {
            view = new ActivityView(view.id(), view.projectId(), view.cardId(), view.cardKey(),
                    CardSharing.nameless(view.actor()), view.operation(), view.summary(), view.at());
        }
        if (entry.cardId() == null || !hidden.computeIfAbsent(entry.cardId(),
                id -> cards.findById(projectId, id).map(card -> viewAssembler.hiddenFrom(role, card)).orElse(false))) {
            return view;
        }
        return new ActivityView(view.id(), view.projectId(), view.cardId(), view.cardKey(), view.actor(),
                view.operation(), RESTRICTED_SUMMARY, view.at());
    }
}
