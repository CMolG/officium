package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.ports.ProjectSharingRepository;

import java.util.List;

/**
 * What a project that hides who works its cards (JAVA-1929) takes off every card a viewer reads: the assignees and the
 * people and agents behind each change. An actor keeps its kind ({@code person} or {@code agent}) and loses its
 * account, name, agent name and machine, so the board still tells a person's change from an agent's.
 */
final class CardSharing {

    private CardSharing() {
    }

    /** Whether this role reads the project's cards without the people: a viewer of a project that hides them. */
    static boolean hidesFrom(Role role, java.util.UUID projectId, ProjectSharingRepository sharing) {
        return role == Role.VIEWER && sharing.find(projectId).map(s -> !s.showWho()).orElse(false);
    }

    static ActorJson nameless(ActorJson actor) {
        return actor == null ? null : new ActorJson(actor.kind(), null, null, null, null);
    }

    static AgentWorkView nameless(AgentWorkView work) {
        return new AgentWorkView(work.cardId(), work.cardKey(), nameless(work.actor()), work.startedAt(),
                work.updatedAt(), work.expiresAt(), work.statuses(), work.model(), work.effort());
    }

    static CardView hidePeople(CardView card) {
        return new CardView(card.id(), card.projectId(), card.key(), card.number(), card.title(), card.description(),
                card.actionPlan(), card.excerpt(), card.status(), card.runState(), card.priority(), card.executor(),
                card.category(), card.order(), card.estimate(), card.epic(), card.tags(), List.of(), card.related(),
                card.blocks(), card.blockedBy(), card.relatedBy(), card.blocked(), card.version(), card.createdAt(),
                card.updatedAt(), nameless(card.createdBy()), nameless(card.updatedBy()), card.humanEditedAt(),
                nameless(card.humanEditedBy()), card.humanEditReviewedAt(), card.humanEditPending(), card.sprintId(),
                card.rank(), card.signals(), card.subtype(), card.eligibleRoles(), card.phase(), card.timeBoxEndsAt(),
                card.formQuestions(), card.runConfig(), card.runConfigs(), card.mods(), card.loggedHours(),
                card.rejection(), card.reviewReturns().stream().map(CardSharing::nameless).toList(),
                card.reviewRework(), card.lineage(), card.escapedDefects().stream().map(CardSharing::nameless).toList(),
                card.qualityRegressionTriggered(),
                card.reviewOutcomes().stream().map(CardSharing::nameless).toList(), card.workflow(),
                card.workflowProblems(), card.workflowFrom(), card.precedence(), card.checkpointProgress(),
                card.rolePins(), card.wakeReason(), card.visibility(), card.changedAt());
    }

    private static CardView.ReviewReturnView nameless(CardView.ReviewReturnView r) {
        return new CardView.ReviewReturnView(r.id(), r.at(), nameless(r.by()), r.role(), r.from(), r.to(),
                r.reasons(), r.commentId(), r.severity());
    }

    private static CardView.EscapedDefectView nameless(CardView.EscapedDefectView d) {
        return new CardView.EscapedDefectView(d.id(), d.at(), nameless(d.by()), d.correctiveKey(), d.escapedIn(),
                d.qualityDimension(), d.violatedRules());
    }

    private static CardView.ReviewOutcomeView nameless(CardView.ReviewOutcomeView o) {
        return new CardView.ReviewOutcomeView(o.id(), o.at(), nameless(o.by()), o.role(), o.from(), o.to(),
                o.verdict(), o.ruleViolations(), o.scorecard(), o.observations(), o.reviewReturnId());
    }
}
