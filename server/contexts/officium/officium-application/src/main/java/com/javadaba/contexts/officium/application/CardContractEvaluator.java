package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.EpicStatus;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.LineageContract;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ReviewQuality;
import com.javadaba.contexts.officium.domain.ReviewReturns;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardCommentRepository;
import com.javadaba.contexts.officium.domain.ports.CardLinkRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * A card's contract as its reader sees it (card://JAVA-2602): every status it could move to, checked with the same
 * {@link TransitionContracts} a move runs, without writing anything. It answers on the MCP reads an agent plans
 * from ({@code cards.get}, {@code cards.next}, {@code cards.unit}), so an agent sees what a move needs before it is
 * refused for it. The lookups are read once for all statuses.
 */
@ApplicationScoped
public class CardContractEvaluator {

    private static final List<String> MOVE_PARAMS = List.of("expectedVersion", "status", "position");

    private final CardRepository cards;
    private final CardLinkRepository links;
    private final CardCommentRepository comments;
    private final CardViewAssembler assembler;
    private final QualityLedger quality;
    private final ProjectAccessGuard guard;
    private CapabilityRules capabilityRules;

    @Inject
    public CardContractEvaluator(CardRepository cards, CardLinkRepository links, CardCommentRepository comments,
            CardViewAssembler assembler, QualityLedger quality, ProjectAccessGuard guard,
            CapabilityRules capabilityRules) {
        this(cards, links, comments, assembler, quality, guard);
        this.capabilityRules = capabilityRules;
    }

    public CardContractEvaluator(CardRepository cards, CardLinkRepository links, CardCommentRepository comments,
            CardViewAssembler assembler, QualityLedger quality, ProjectAccessGuard guard) {
        this.cards = cards;
        this.links = links;
        this.comments = comments;
        this.assembler = assembler;
        this.quality = quality;
        this.guard = guard;
    }

    /** The contract of {@code view}'s card for {@code actor}; null when the card is gone. */
    public CardContractView of(UUID accountId, CardView view, Actor actor) {
        if (view == null) {
            return null;
        }
        ProjectAccessGuard.Access access = guard.requireAccess(view.projectId(), accountId);
        Card card = cards.findByKey(view.projectId(), view.key()).filter(c -> !c.deleted()).orElse(null);
        if (card == null) {
            return null;
        }
        TransitionContracts contracts = TransitionContracts.of(card, cards, links, comments, assembler, quality)
                .withCapabilities(capabilityRules, false)
                .memoized();
        List<CardContractView.Transition> transitions = Arrays.stream(Status.values())
                .filter(to -> to != card.status() && to != Status.REJECTED)
                .map(to -> transition(card, to, actor, contracts, access))
                .toList();
        return new CardContractView(card.projectId(), card.version(), transitions,
                preconditions(view, access.role()));
    }

    private CardContractView.Transition transition(Card card, Status to, Actor actor, TransitionContracts contracts,
            ProjectAccessGuard.Access access) {
        List<CardContractView.Refusal> unmet = new ArrayList<>();
        if (!access.role().atLeast(Role.EDITOR)) {
            unmet.add(new CardContractView.Refusal("forbidden", "Moving a card needs the editor role"));
        }
        check(unmet, () -> {
            if (card.category() == Category.EPIC) {
                EpicStatus.requireManualMove(card, cards.findAllByProject(card.projectId()), to);
            }
        });
        check(unmet, () -> contracts.require(card, to, actor, access.project().definitionOfDone()));
        check(unmet, () -> LineageContract.require(actor.kind(), card.executor(), card.category(), card.status(), to,
                card.description(), card.key(),
                origin -> cards.findByKey(card.projectId(), origin).filter(c -> !c.deleted()).isPresent()));
        return new CardContractView.Transition(to.wire(), unmet.isEmpty(), unmet,
                requires(card.status(), card.executor(), to, actor));
    }

    private static void check(List<CardContractView.Refusal> unmet, Runnable contract) {
        try {
            contract.run();
        } catch (OfficiumException refused) {
            unmet.add(new CardContractView.Refusal(refused.code(),
                    refused.getMessage() == null ? refused.code() : refused.getMessage()));
        }
    }

    /** What the move to {@code to} carries: the move's own params, and a review exit's record. */
    static List<String> requires(Status from, Executor executor, Status to, Actor actor) {
        List<String> params = new ArrayList<>(MOVE_PARAMS);
        boolean agent = actor.kind() == ActorKind.AGENT;
        if (ReviewReturns.isSendBack(from, to)) {
            params.add("reviewReturn");
        }
        if (agent && executor == Executor.AI && ReviewQuality.isApproval(from, to)) {
            params.add("qualityScorecard");
        }
        if (agent) {
            params.add("role");
        }
        return List.copyOf(params);
    }

    private static CardContractView.Preconditions preconditions(CardView view, Role role) {
        List<String> met = new ArrayList<>();
        List<String> unmet = new ArrayList<>();
        sort(role.atLeast(Role.EDITOR), "editor-access", met, unmet);
        sort(!view.blocked(), "not-blocked", met, unmet);
        sort(view.eligibleRoles() != null && !view.eligibleRoles().isEmpty(), "eligible-role", met, unmet);
        if (Executor.AI.wire().equals(view.executor()) && !Category.EPIC.wire().equals(view.category())) {
            sort(view.workflow() != null, "workflow", met, unmet);
            sort(view.actionPlan() != null && !view.actionPlan().isBlank(), "action-plan", met, unmet);
        }
        return new CardContractView.Preconditions(List.copyOf(met), List.copyOf(unmet));
    }

    private static void sort(boolean holds, String name, List<String> met, List<String> unmet) {
        (holds ? met : unmet).add(name);
    }
}
