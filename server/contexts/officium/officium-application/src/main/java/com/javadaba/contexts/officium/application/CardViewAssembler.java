package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardLink;
import com.javadaba.contexts.officium.domain.CardLinkLists;
import com.javadaba.contexts.officium.domain.CardVisibility;
import com.javadaba.contexts.officium.domain.CardWorkflow;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.CategoryContracts;
import com.javadaba.contexts.officium.domain.DeliveryFlow;
import com.javadaba.contexts.officium.domain.EpicCheckpoints;
import com.javadaba.contexts.officium.domain.EpicChildren;
import com.javadaba.contexts.officium.domain.EscapedDefect;
import com.javadaba.contexts.officium.domain.GoverningWorkflow;
import com.javadaba.contexts.officium.domain.ModRules;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ReviewOutcome;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.CardComment;
import com.javadaba.contexts.officium.domain.PlanTrace;
import com.javadaba.contexts.officium.domain.ReviewChecklist;
import com.javadaba.contexts.officium.domain.ReviewReturn;
import java.time.Instant;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.RoleMatrix;
import com.javadaba.contexts.officium.domain.RunShuffle;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.ActivityRepository;
import com.javadaba.contexts.officium.domain.ports.CardFormRepository;
import com.javadaba.contexts.officium.domain.ports.CardLinkRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardRestrictionRepository;
import com.javadaba.contexts.officium.domain.ports.CardReviewReturnRepository;
import com.javadaba.contexts.officium.domain.ports.CardTimeEntryRepository;
import com.javadaba.contexts.officium.domain.ToolTier;
import com.javadaba.contexts.officium.domain.ports.PrecedenceRepository;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import com.javadaba.contexts.officium.domain.ports.RolePinRepository;
import com.javadaba.contexts.officium.domain.ports.ProjectSharingRepository;
import com.javadaba.contexts.officium.domain.ports.WakeReasonsRepository;
import com.javadaba.contexts.officium.domain.WakeReasons;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds the wire {@link CardView} of cards: their links, form questions, time box and logged hours.
 * Lists read the role matrix, the form counts, the hours, the links and the blockers once, not once
 * per card (JAVA-1375), so a board's full load runs a constant number of queries.
 */
@ApplicationScoped
public class CardViewAssembler {

    private final CardRepository cards;
    private final CardLinkRepository links;
    private final RoleMatrixService roleMatrices;
    private final ActivityRepository activityLog;
    private final CardFormRepository cardForms;
    private final CardTimeEntryRepository entries;
    private final CardReviewReturnRepository reviewReturns;
    private final QualityLedger quality;
    private final RoleCatalog catalog;
    private final PrecedenceRepository precedence;
    private final RolePinRepository rolePins;
    private final WakeReasonsRepository wakeReasons;
    private final CardRestrictionRepository restrictions;
    private final ProjectSharingRepository sharing;

    @Inject
    public CardViewAssembler(CardRepository cards, CardLinkRepository links, RoleMatrixService roleMatrices,
            ActivityRepository activityLog, CardFormRepository cardForms, CardTimeEntryRepository entries,
            CardReviewReturnRepository reviewReturns, QualityLedger quality, RoleCatalog catalog,
            PrecedenceRepository precedence, RolePinRepository rolePins, WakeReasonsRepository wakeReasons,
            CardRestrictionRepository restrictions, ProjectSharingRepository sharing) {
        this.sharing = sharing;
        this.restrictions = restrictions;
        this.wakeReasons = wakeReasons;
        this.precedence = precedence;
        this.rolePins = rolePins;
        this.quality = quality;
        this.catalog = catalog;
        this.cards = cards;
        this.links = links;
        this.roleMatrices = roleMatrices;
        this.activityLog = activityLog;
        this.cardForms = cardForms;
        this.entries = entries;
        this.reviewReturns = reviewReturns;
    }

    CardView view(Card card) {
        return view(card, roleMatrices.effective(card.projectId()));
    }

    /** The workflow that governs the card (card://JAVA-1885): its epic's part once the epic's is written. */
    GoverningWorkflow governing(Card card) {
        return GoverningWorkflow.of(card, cards);
    }

    /** What is wrong with the workflow that governs the card, against the card now: empty when none does or it fits. */
    List<CardWorkflow.Problem> workflowProblems(Card card, GoverningWorkflow governing) {
        return governing.problems(roleMatrices.effective(card.projectId()), catalog.rules(), card);
    }

    CardView view(Card card, RoleMatrix matrix) {
        return view(card, matrix, cards.changedAtByIds(List.of(card.id())).get(card.id()));
    }

    /**
     * The card's detail for one open (JAVA-1634). A browser keeps the answer and compares {@code changedAt} later, so
     * the marker is read BEFORE the body is loaded: a write in between only makes the label older than the body,
     * which is re-read once too often, never shown as current when stale. {@code resolved} only names the card.
     */
    CardView detail(Card resolved) {
        Instant marker = cards.changedAtByIds(List.of(resolved.id())).get(resolved.id());
        Card card = cards.findById(resolved.projectId(), resolved.id()).filter(c -> !c.deleted())
                .orElseThrow(() -> OfficiumException.notFound("card_not_found", "No such card"));
        return view(card, roleMatrices.effective(card.projectId()), marker);
    }

    private CardView view(Card card, RoleMatrix matrix, Instant marker) {
        Integer formQuestions = card.executor() == Executor.HUMAN
                ? cardForms.questionCounts(List.of(card.id())).get(card.id())
                : null;
        return build(card, matrix, roleMatrices.shuffle(card.projectId(), matrix),
                roleMatrices.routing(card.projectId()), catalog.rules(), catalog.toolTiers(), formQuestions,
                entries.totalHoursByCards(List.of(card.id())),
                links.findByCard(card.id()), cards.blockerStatusById(card.id()),
                reviewReturns.listByCard(card.id()),
                quality.escapedDefects().listByOrigins(List.of(card.id())).getOrDefault(card.id(), List.of()),
                quality.reviewOutcomes().listByCards(List.of(card.id())).getOrDefault(card.id(), List.of()),
                CardViewParts.mark(card, CardPrecedence.rankingOf(precedence, cards, card.projectId())),
                governing(card),
                progressByEpic(card.projectId(), List.of(card)).get(card.key()))
                .withCapabilities(catalog.capabilities(card.projectId()), null)
                .withRolePins(rolePins.listByCard(card.id()).stream().map(RolePinView::of).toList())
                .withWakeReason(WakeReasonViews.reasonOf(wakeList(card.projectId(), List.of(card)), card))
                .withVisibility(visibilityOf(card, restrictions.liftedAmong(List.of(card.id()))))
                .withChangedAt(marker);
    }

    /** How the card reads for someone who can read it: restricted while it is a security card not yet done or lifted. */
    private static CardVisibilityView visibilityOf(Card card, Map<UUID, CardRestrictionRepository.Lift> lifts) {
        CardRestrictionRepository.Lift lift = lifts.get(card.id());
        boolean restricted = CardVisibility.restricted(card, lift == null ? null : lift.liftedAt());
        return CardVisibilityView.of(restricted ? CardVisibility.Level.RESTRICTED : CardVisibility.Level.OPEN, lift);
    }

    /**
     * The card as this role reads it: the placeholder when it is restricted and the role cannot read it, and without
     * its people when the project hides them from viewers (JAVA-1929).
     */
    CardView seenBy(Role role, CardView card) {
        return seenBy(role, card, CardSharing.hidesFrom(role, card.projectId(), sharing));
    }

    private CardView seenBy(Role role, CardView card, boolean hidePeople) {
        boolean hidden = CardVisibility.Level.RESTRICTED.wire().equals(card.visibility().level())
                && !role.atLeast(Role.EDITOR);
        CardView read = hidden
                ? CardRedaction.redact(card, new CardVisibilityView(CardVisibility.Level.REDACTED.wire(),
                        card.visibility().liftedBy(), card.visibility().liftedAt()))
                : card;
        return hidePeople ? CardSharing.hidePeople(read) : read;
    }

    /** Whether this role reads the project without its people (JAVA-1929). */
    boolean hidesPeopleFrom(Role role, UUID projectId) {
        return CardSharing.hidesFrom(role, projectId, sharing);
    }

    List<CardView> changeViews(UUID projectId, Role role, List<Card> changed) {
        return seenBy(role, changeViews(projectId, changed));
    }

    /** True when the card is a restricted security card this role may not read (card://JAVA-871). */
    boolean hiddenFrom(Role role, Card card) {
        CardRestrictionRepository.Lift lift = restrictions.liftedAmong(List.of(card.id())).get(card.id());
        return !CardVisibility.readableBy(card, lift == null ? null : lift.liftedAt(), role);
    }

    /** The ids, among these cards, of the restricted security cards this role may not read (card://JAVA-871). */
    Set<UUID> hiddenFrom(Role role, List<Card> list) {
        if (role.atLeast(Role.EDITOR) || list.isEmpty()) {
            return Set.of();
        }
        Map<UUID, CardRestrictionRepository.Lift> lifts = restrictions
                .liftedAmong(list.stream().map(Card::id).toList());
        return list.stream()
                .filter(card -> !CardVisibility.readableBy(card,
                        lifts.get(card.id()) == null ? null : lifts.get(card.id()).liftedAt(), role))
                .map(Card::id)
                .collect(Collectors.toSet());
    }

    List<CardView> seenBy(Role role, List<CardView> cards) {
        Map<UUID, Boolean> hidePeople = new HashMap<>();
        return cards.stream().map(card -> seenBy(role, card, hidePeople.computeIfAbsent(card.projectId(),
                id -> CardSharing.hidesFrom(role, id, sharing)))).toList();
    }

    private WakeReasons.Listing wakeList(UUID projectId, List<Card> list) {
        return list.stream().anyMatch(card -> card.executor() == Executor.HUMAN)
                ? wakeReasons.find(projectId).map(WakeReasonsRepository.Stored::list).orElse(WakeReasons.Listing.OFF)
                : WakeReasons.Listing.OFF;
    }

    List<CardView> views(UUID projectId, List<Card> list) {
        return views(projectId, list, progressByEpic(projectId, list));
    }

    /**
     * The change feed's views (card://JAVA-1873): a card that changed changes its epic's progress, so the epic rides
     * along even when it did not change itself, and a board holding a copy never keeps a stale "N/M" on its face.
     */
    List<CardView> changeViews(UUID projectId, List<Card> changed) {
        if (changed.stream().noneMatch(card -> card.category() == Category.EPIC
                || card.epic() != null && !card.epic().isBlank())) {
            return views(projectId, changed, Map.of());
        }
        List<Card> project = cards.findAllByProject(projectId).stream().filter(card -> !card.deleted()).toList();
        return views(projectId,
                Stream.concat(changed.stream(), EpicChildren.epicsTouchedBy(changed, project).stream()).toList(),
                EpicCheckpoints.progressByEpic(project));
    }

    /** Each listed epic's progress, from one read of the project's cards; a list with no epic reads nothing. */
    private Map<String, EpicCheckpoints.Progress> progressByEpic(UUID projectId, List<Card> list) {
        return list.stream().anyMatch(card -> card.category() == Category.EPIC)
                ? EpicCheckpoints.progressByEpic(cards.findAllByProject(projectId))
                : Map.of();
    }

    private List<CardView> views(UUID projectId, List<Card> list, Map<String, EpicCheckpoints.Progress> progress) {
        if (list.isEmpty()) {
            return List.of();
        }
        RoleMatrix matrix = roleMatrices.effective(projectId);
        ModRules rules = catalog.rules();
        Map<String, ToolTier> toolTiers = catalog.toolTiers();
        var capabilities = catalog.capabilities(projectId);
        Map<UUID, Integer> formQuestions = cardForms.questionCounts(
                list.stream().filter(card -> card.executor() == Executor.HUMAN).map(Card::id).toList());
        List<UUID> ids = list.stream().map(Card::id).toList();
        Map<UUID, Double> hours = entries.totalHoursByCards(ids);
        // A link between two listed cards belongs to both of them.
        Map<UUID, List<CardLink>> linksByCard = new HashMap<>();
        for (CardLink link : links.findByCards(ids)) {
            linksByCard.computeIfAbsent(link.sourceCardId(), id -> new ArrayList<>()).add(link);
            linksByCard.computeIfAbsent(link.targetCardId(), id -> new ArrayList<>()).add(link);
        }
        Map<UUID, Map<UUID, Status>> blockers = cards.blockerStatusByCard(ids);
        Map<UUID, List<ReviewReturn>> returns = reviewReturns.listByCards(ids);
        Map<UUID, List<EscapedDefect>> escaped = quality.escapedDefects().listByOrigins(ids);
        Map<UUID, List<ReviewOutcome>> outcomes = quality.reviewOutcomes().listByCards(ids);
        CardPrecedence.Ranking ranking = CardPrecedence.rankingOf(precedence, cards, projectId);
        RunShuffle shuffle = roleMatrices.shuffle(projectId, matrix);
        RunRouting routing = roleMatrices.routing(projectId);
        Function<Card, GoverningWorkflow> governing = GoverningWorkflow.over(list, cards);
        WakeReasons.Listing wake = wakeList(projectId, list);
        Map<UUID, CardRestrictionRepository.Lift> lifts = restrictions.liftedAmong(ids);
        Map<UUID, Instant> markers = cards.changedAtByIds(ids);
        return list.stream().map(card -> build(card, matrix, shuffle, routing, rules, toolTiers,
                formQuestions.get(card.id()), hours,
                linksByCard.getOrDefault(card.id(), List.of()), blockers.getOrDefault(card.id(), Map.of()),
                returns.getOrDefault(card.id(), List.of()), escaped.getOrDefault(card.id(), List.of()),
                outcomes.getOrDefault(card.id(), List.of()), CardViewParts.mark(card, ranking), governing.apply(card),
                progress.get(card.key())).withCapabilities(capabilities, null)
                .withWakeReason(WakeReasonViews.reasonOf(wake, card))
                .withVisibility(visibilityOf(card, lifts)).withChangedAt(markers.get(card.id()))).toList();
    }

    /** The view of a card created by this batch, from the batch's own links; it has no time yet. */
    CardView viewOfNewCard(Card card, List<CardLink> batchLinks, Map<UUID, Status> newStatuses,
            RoleMatrix matrix, CardPrecedence.Ranking ranking) {
        List<CardLink> own = batchLinks.stream()
                .filter(link -> link.sourceCardId().equals(card.id()) || link.targetCardId().equals(card.id()))
                .toList();
        // Only new cards are link sources here, so every blocker's status is in the batch's own map.
        CardLinkLists lists = CardLinkLists.of(card, own, newStatuses);
        // A card created In progress has no move yet: its run started when it was created.
        return CardView.of(card, lists, matrix, roleMatrices.shuffle(card.projectId(), matrix), catalog.rules(),
                CategoryContracts.timeBoxEndsAt(card, List::of).orElse(null), null, 0, null, List.of(), List.of(),
                List.of(), catalog.toolTiers(), CardViewParts.mark(card, ranking), governing(card), null,
                roleMatrices.routing(card.projectId())).withCapabilities(catalog.capabilities(card.projectId()), null)
                .withVisibility(visibilityOf(card, Map.of()));
    }

    /** One card's send-backs, oldest first (card://JAVA-1443: the rework cap reads them on every move into or out of review). */
    List<ReviewReturn> returnsOf(UUID cardId) {
        return reviewReturns.listByCard(cardId);
    }

    /** The send-backs of {@code cardIds} in one read, oldest first; a card with none has no entry (card://JAVA-2668). */
    Map<UUID, List<ReviewReturn>> returnsOf(Collection<UUID> cardIds) {
        return cardIds.isEmpty() ? Map.of() : reviewReturns.listByCards(cardIds);
    }

    /** Every send-back of the project, by card (card://JAVA-1416): what OQL's `reviewReturns` and `returnReason` read. */
    Map<UUID, List<ReviewReturn>> returnsByCard(UUID projectId) {
        Map<UUID, List<ReviewReturn>> byCard = new HashMap<>();
        reviewReturns.listByProject(projectId)
                .forEach(entry -> byCard.computeIfAbsent(entry.cardId(), id -> new ArrayList<>()).add(entry));
        return byCard;
    }

    /**
     * The comments of the card's last Review window ending at its last send-back, the send-back's own comment last
     * (card://JAVA-2850); empty when the card was never sent back or that comment is gone.
     */
    List<CardComment> lastReviewWindow(Card card, List<CardComment> comments) {
        List<ReviewReturn> sent = reviewReturns.listByCard(card.id());
        if (sent.isEmpty() || sent.getLast().commentId() == null) {
            return List.of();
        }
        ReviewReturn last = sent.getLast();
        Instant entry = ReviewChecklist.reviewStart(card.createdAt(),
                movesOf(card).stream().filter(move -> !move.at().isAfter(last.at())).toList());
        return PlanTrace.lastReviewWindow(comments, entry, last.commentId());
    }

    /** The card's moves, oldest first, read through the activity log's index on the card. */
    List<DeliveryFlow.Move> movesOf(Card card) {
        return activityLog.listByCard(card.projectId(), card.id(), "card.moved").stream()
                .map(DeliveryFlow::moveOf).flatMap(Optional::stream)
                .filter(move -> move.cardId().equals(card.id()))
                .toList();
    }

    private CardView build(Card card, RoleMatrix matrix, RunShuffle shuffle, RunRouting routing, ModRules rules,
            Map<String, ToolTier> toolTiers,
            Integer formQuestions, Map<UUID, Double> hours, List<CardLink> cardLinks, Map<UUID, Status> blockers,
            List<ReviewReturn> returns, List<EscapedDefect> escaped, List<ReviewOutcome> outcomes,
            CardView.PrecedenceMark precedence, GoverningWorkflow governing, EpicCheckpoints.Progress progress) {
        CardLinkLists lists = CardLinkLists.of(card, cardLinks, blockers);
        return CardView.of(card, lists, matrix, shuffle, rules,
                CategoryContracts.timeBoxEndsAt(card, () -> movesOf(card)).orElse(null), formQuestions,
                hours.getOrDefault(card.id(), 0.0), namedCardKey(card), returns, escaped, outcomes, toolTiers,
                precedence, governing, progress, routing);
    }

    /** The key of the card a rejection names (card://JAVA-1415), read only for a rejected card naming one. */
    private String namedCardKey(Card card) {
        if (card.rejection() == null || card.rejection().cardId() == null) {
            return null;
        }
        return cards.findById(card.projectId(), card.rejection().cardId()).filter(named -> !named.deleted())
                .map(Card::key).orElse(null);
    }
}
