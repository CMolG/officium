package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.application.github.DevLinkView;
import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.HoldoutVisibility;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.DevLinkRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/** One card's full detail ({@link CardDetailView}), composed ONCE for both REST and MCP (contract
 *  §1.1). It is its own bean, not a {@link CardService} method, because the per-card services it
 *  reads already depend on {@code CardService}: putting it there would close a cycle. */
@ApplicationScoped
public class CardDetailService {

    private final CardService cards;
    private final CardCommentService comments;
    private final CardTimeService time;
    private final CardAttachmentService attachments;
    private final DevLinkRepository development;
    private final CardFormService forms;
    private final EpicSweeps sweeps;
    private final ProjectAccessGuard guard;
    private final QualityLedger quality;

    @Inject
    public CardDetailService(CardService cards, CardCommentService comments, CardTimeService time,
            CardAttachmentService attachments, DevLinkRepository development, CardFormService forms,
            EpicSweeps sweeps, ProjectAccessGuard guard, QualityLedger quality) {
        this.guard = guard;
        this.quality = quality;
        this.cards = cards;
        this.comments = comments;
        this.time = time;
        this.attachments = attachments;
        this.development = development;
        this.forms = forms;
        this.sweeps = sweeps;
    }

    /** A person's read (REST: always the session cookie): holdout checks are served when the project has them on. */
    public CardDetailView get(UUID accountId, UUID projectId, String keyOrId) {
        return get(accountId, projectId, keyOrId, ActorKind.PERSON);
    }

    /**
     * {@code reader} decides whether the card's holdout checks ride along (card://JAVA-2156): only when the project has
     * them on and {@link HoldoutVisibility} lets this reader see them in the card's status. Withheld, the field is
     * absent: no count, no marker.
     */
    public CardDetailView get(UUID accountId, UUID projectId, String keyOrId, ActorKind reader) {
        // The view comes first on purpose (JAVA-1634): its changedAt is read before every other read below, so a
        // write in between only makes a cached detail look older than its body, never fresher.
        CardView view = cards.get(accountId, projectId, keyOrId);
        if (CardVisibility.Level.REDACTED.wire().equals(view.visibility().level())) {
            return new CardDetailView(view, List.of(), List.of(), List.of(), List.of(), null, null, null, List.of());
        }
        List<TimeEntryView> timeViews = time.list(accountId, projectId, keyOrId).stream()
                .map(e -> TimeEntryView.of(e, view.key()))
                .toList();
        List<AttachmentView> attachmentViews = attachments.list(accountId, projectId, keyOrId).stream()
                .map(AttachmentView::of)
                .toList();
        List<DevLinkView> developmentViews = development.listByCard(view.id()).stream().map(DevLinkView::of).toList();
        List<Status> children = cards.epicChildren(projectId, view);
        List<CheckpointView> checkpoints = sweeps.checkpoints(projectId, view,
                guard.requireAccess(projectId, accountId).role());
        return new CardDetailView(view, comments.list(accountId, projectId, keyOrId), timeViews, attachmentViews,
                developmentViews, children == null ? null : children.size(),
                children == null ? null : (int) children.stream().filter(s -> !s.closed()).count(),
                forms.find(accountId, projectId, keyOrId).orElse(null), checkpoints,
                holdoutChecks(projectId, view, reader));
    }

    private List<HoldoutCheckView> holdoutChecks(UUID projectId, CardView view, ActorKind reader) {
        if (!HoldoutVisibility.visible(reader, Status.fromWire(view.status()))) {
            return null;
        }
        return quality.holdoutEnabled(projectId)
                ? quality.holdout().listByCard(view.id()).stream().map(HoldoutCheckView::of).toList()
                : null;
    }
}
