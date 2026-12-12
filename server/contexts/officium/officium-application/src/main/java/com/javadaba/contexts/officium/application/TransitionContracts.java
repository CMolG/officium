package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Project;
import com.javadaba.contexts.officium.domain.SendBack;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardComment;
import com.javadaba.contexts.officium.domain.CardWorkflow;
import com.javadaba.contexts.officium.domain.CardRules;
import com.javadaba.contexts.officium.domain.Category;
import com.javadaba.contexts.officium.domain.CategoryContracts;
import com.javadaba.contexts.officium.domain.DefinitionOfDone;
import com.javadaba.contexts.officium.domain.ExhaustiveReview;
import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.GoverningWorkflow;
import com.javadaba.contexts.officium.domain.HoldoutCheck;
import com.javadaba.contexts.officium.domain.HoldoutContract;
import com.javadaba.contexts.officium.domain.ReviewQuality;
import com.javadaba.contexts.officium.domain.InProgressContract;
import com.javadaba.contexts.officium.domain.PlanContract;
import com.javadaba.contexts.officium.domain.ReviewChecklist;
import com.javadaba.contexts.officium.domain.ReviewReturns;
import com.javadaba.contexts.officium.domain.RunState;
import com.javadaba.contexts.officium.domain.Signal;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.LinkType;
import com.javadaba.contexts.officium.domain.ports.CardCommentRepository;
import com.javadaba.contexts.officium.domain.ports.CardLinkRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Every contract a card's move to another status must meet, in the order they are checked: its category's
 * entry, exit, shipped blockers and follow-up ({@link CategoryContracts}), then a plan before it leaves Refine
 * ({@link PlanContract}, JAVA-915), then In progress before it leaves To do for later work
 * ({@link InProgressContract}, JAVA-1042). The lookups are suppliers so a check that does not apply costs no query.
 */
record TransitionContracts(Supplier<List<CardComment>> commentsThisRun,
        Supplier<List<CategoryContracts.Blocker>> blockers, Supplier<List<Category>> linked,
        Supplier<List<CardComment>> commentsSinceReview, Supplier<GoverningWorkflow> workflow,
        Function<GoverningWorkflow, List<CardWorkflow.Problem>> workflowProblems,
        Supplier<List<HoldoutCheck>> holdoutChecks, BooleanSupplier testablePlans,
        Supplier<ExhaustiveReview> exhaustiveReview, Supplier<List<CardComment>> lastReviewWindow,
        java.util.function.BiConsumer<Card, Status> capabilityCheck) {

    TransitionContracts withCapabilities(CapabilityRules rules, boolean persist) {
        return rules == null ? this : withCapabilities(persist ? rules::require : rules::preview);
    }

    TransitionContracts withCapabilities(java.util.function.BiConsumer<Card, Status> check) {
        return new TransitionContracts(commentsThisRun, blockers, linked, commentsSinceReview, workflow,
                workflowProblems, holdoutChecks, testablePlans, exhaustiveReview, lastReviewWindow, check);
    }

    TransitionContracts(Supplier<List<CardComment>> commentsThisRun, Supplier<List<CategoryContracts.Blocker>> blockers,
            Supplier<List<Category>> linked, Supplier<List<CardComment>> commentsSinceReview,
            Supplier<GoverningWorkflow> workflow,
            Function<GoverningWorkflow, List<CardWorkflow.Problem>> workflowProblems,
            Supplier<List<HoldoutCheck>> holdoutChecks, BooleanSupplier testablePlans,
            Supplier<ExhaustiveReview> exhaustiveReview, Supplier<List<CardComment>> lastReviewWindow) {
        this(commentsThisRun, blockers, linked, commentsSinceReview, workflow, workflowProblems, holdoutChecks,
                testablePlans, exhaustiveReview, lastReviewWindow, (card, to) -> {
                });
    }

    /** A contract set with no send-back history (card://JAVA-2850). */
    TransitionContracts(Supplier<List<CardComment>> commentsThisRun, Supplier<List<CategoryContracts.Blocker>> blockers,
            Supplier<List<Category>> linked, Supplier<List<CardComment>> commentsSinceReview,
            Supplier<GoverningWorkflow> workflow,
            Function<GoverningWorkflow, List<CardWorkflow.Problem>> workflowProblems,
            Supplier<List<HoldoutCheck>> holdoutChecks, BooleanSupplier testablePlans,
            Supplier<ExhaustiveReview> exhaustiveReview) {
        this(commentsThisRun, blockers, linked, commentsSinceReview, workflow, workflowProblems, holdoutChecks,
                testablePlans, exhaustiveReview, List::of);
    }

    /** A contract set whose project has not turned exhaustive review on. */
    TransitionContracts(Supplier<List<CardComment>> commentsThisRun, Supplier<List<CategoryContracts.Blocker>> blockers,
            Supplier<List<Category>> linked, Supplier<List<CardComment>> commentsSinceReview,
            Supplier<GoverningWorkflow> workflow,
            Function<GoverningWorkflow, List<CardWorkflow.Problem>> workflowProblems,
            Supplier<List<HoldoutCheck>> holdoutChecks, BooleanSupplier testablePlans) {
        this(commentsThisRun, blockers, linked, commentsSinceReview, workflow, workflowProblems, holdoutChecks,
                testablePlans, () -> ExhaustiveReview.OFF);
    }

    /**
     * The contracts of {@code card}'s move, each lookup reading only when its check applies: this run's comments
     * (since the card last entered In progress), its live blockers, and the categories of the live cards linked to
     * it (deleted cards neither block nor count). Moved out of {@code CardService} at its size ceiling (JAVA-1526).
     */
    static TransitionContracts of(Card card, CardRepository cards, CardLinkRepository links,
            CardCommentRepository comments, CardViewAssembler assembler, QualityLedger quality) {
        return new TransitionContracts(
                () -> CategoryContracts.commentsSince(
                        CategoryContracts.runStart(card.createdAt(), assembler.movesOf(card)),
                        comments.listByCard(card.id())),
                () -> links.findByCard(card.id()).stream()
                        .filter(link -> link.type() == LinkType.BLOCKS && link.targetCardId().equals(card.id()))
                        .map(link -> cards.findById(card.projectId(), link.sourceCardId()).filter(c -> !c.deleted()))
                        .flatMap(Optional::stream)
                        .map(blocker -> new CategoryContracts.Blocker(blocker.key(), blocker.status()))
                        .toList(),
                () -> links.findByCard(card.id()).stream()
                        .map(link -> link.sourceCardId().equals(card.id()) ? link.targetCardId() : link.sourceCardId())
                        .map(id -> cards.findById(card.projectId(), id).filter(c -> !c.deleted()))
                        .flatMap(Optional::stream)
                        .map(Card::category)
                        .toList(),
                () -> CategoryContracts.commentsSince(
                        ReviewChecklist.reviewStart(card.createdAt(), assembler.movesOf(card)),
                        comments.listByCard(card.id())),
                () -> assembler.governing(card), governing -> assembler.workflowProblems(card, governing),
                () -> quality.holdoutChecksOf(card.projectId(), card.id()),
                () -> quality.testablePlansEnabled(card.projectId()),
                () -> quality.exhaustiveReviewEnabled(card.projectId())
                        ? ExhaustiveReview.on(key -> cards.findByKey(card.projectId(), key)
                                .filter(c -> !c.deleted() && c.executor() == Executor.HUMAN && !c.status().closed())
                                .isPresent())
                        : ExhaustiveReview.OFF,
                () -> assembler.lastReviewWindow(card, comments.listByCard(card.id())));
    }

    /**
     * The same contracts with every lookup read at most once (card://JAVA-2602): a card's contract view checks each
     * status it could move to, and would otherwise read its comments and links once per status.
     */
    TransitionContracts memoized() {
        return new TransitionContracts(once(commentsThisRun), once(blockers), once(linked), once(commentsSinceReview),
                once(workflow), workflowProblems, once(holdoutChecks), onceBoolean(testablePlans),
                once(exhaustiveReview), once(lastReviewWindow), capabilityCheck);
    }

    private static BooleanSupplier onceBoolean(BooleanSupplier lookup) {
        Supplier<Boolean> once = once(lookup::getAsBoolean);
        return once::get;
    }

    private static <T> Supplier<T> once(Supplier<T> lookup) {
        return new Supplier<>() {
            private T value;
            private boolean done;

            @Override
            public T get() {
                if (!done) {
                    value = lookup.get();
                    done = true;
                }
                return value;
            }
        };
    }

    void require(Card current, Status to, Actor actor, List<String> definitionOfDone) {
        require(current, to, actor, definitionOfDone, null);
    }

    void require(Card current, Status to, Actor actor, Project project, SendBack sendBack) {
        require(current, to, actor, project.definitionOfDone(), sendBack == null ? null : sendBack.findings());
    }

    private void require(Card current, Status to, Actor actor, List<String> definitionOfDone, CardComment summary) {
        capabilityCheck.accept(current, to);
        Status from = current.status();
        CardRules.requireNotDeployed(current.category(), to);
        CategoryContracts.requireEntry(actor.kind(), current.executor(), current.category(), from, to,
                current.description());
        CategoryContracts.requireExit(actor.kind(), current.executor(), current.category(), from, to,
                commentsThisRun);
        DefinitionOfDone.require(actor.kind(), current, to, definitionOfDone, commentsThisRun);
        CategoryContracts.requireBlockersShipped(actor.kind(), current.executor(), current.category(), from, to,
                blockers);
        CategoryContracts.requireFollowUp(actor.kind(), current.executor(), current.category(), from, to, linked);
        // Its epic is read only for a move out of Refine, the one move whose contract asks for the workflow.
        GoverningWorkflow governing = from == Status.REFINE ? workflow.get() : GoverningWorkflow.own(current);
        // The project's setting is read only for a Refine exit of a category it reaches.
        boolean testable = from == Status.REFINE && PlanContract.testableOnSetting(current.category())
                && testablePlans.getAsBoolean();
        PlanContract.requireExit(current.executor(), current.category(), from, to, governing,
                governing.workflow() == null ? List.of() : workflowProblems.apply(governing), current.actionPlan(),
                testable, current.signals().contains(Signal.TOUCHES_UI));
        InProgressContract.requireWorkedInProgress(actor.kind(), current.executor(), current.category(), from, to);
        // The project's setting is read only for a review exit of a card it reaches.
        boolean reviewExit = ReviewQuality.isApproval(from, to) || ReviewReturns.isSendBack(from, to);
        ExhaustiveReview exhaustive = reviewExit && ExhaustiveReview.reaches(actor.kind(), current)
                ? exhaustiveReview.get()
                : ExhaustiveReview.OFF;
        if (to == Status.REVIEW && (from == Status.TODO || from == Status.DOING)
                && ExhaustiveReview.reaches(actor.kind(), current)) {
            // The project's setting is read only for an agent's move into Review from work.
            exhaustiveReview.get().requirePlanTrace(actor.kind(), current, commentsThisRun, lastReviewWindow);
        }
        exhaustive.requireSendBack(actor.kind(), current, to, commentsSinceReview, summary);
        ReviewChecklist.require(actor.kind(), current, to, commentsSinceReview, exhaustive);
        if (ReviewQuality.isApproval(from, to)) {
            HoldoutContract.require(actor.kind(), current, to, holdoutChecks.get(), commentsSinceReview);
        }
    }

    /** What a run state must meet: a runnable executor, a workable category, and not To do (JAVA-1042). */
    static void requireRun(Card current, RunState runState, Actor actor) {
        CardRules.requireRunnable(current.executor(), runState);
        CardRules.requireWorkable(current.category(), runState);
        InProgressContract.requireRunInProgress(actor.kind(), current.executor(), current.category(),
                current.status(), runState);
    }
}
