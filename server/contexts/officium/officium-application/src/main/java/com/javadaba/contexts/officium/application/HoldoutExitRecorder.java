package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardComment;
import com.javadaba.contexts.officium.domain.HoldoutCheck;
import com.javadaba.contexts.officium.domain.HoldoutContract;
import com.javadaba.contexts.officium.domain.HoldoutVerdict;
import com.javadaba.contexts.officium.domain.HoldoutVerdict.ExitKind;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ReviewQuality;
import com.javadaba.contexts.officium.domain.ReviewReturns;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.CardCommentRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Keeps the reviewer's verdict on each holdout check at an exit from review (card://JAVA-2156): the labels a send-back
 * names as failed (checked before the move, since a label that does not exist is the reviewer's mistake), and the
 * answers table of an approval's comment. The rows are what the metrics read; writing them is best-effort, called by
 * {@link ReviewExitWriter} once the move committed.
 */
final class HoldoutExitRecorder {

    /** What a send-back said about the holdout checks: the failed labels (upper case) and the visible criteria. */
    record Plan(List<String> failed, Boolean visibleCriteriaMet) {
    }

    private final QualityLedger quality;
    private final CardCommentRepository comments;

    HoldoutExitRecorder(QualityLedger quality, CardCommentRepository comments) {
        this.quality = quality;
        this.comments = comments;
    }

    /** Checks the labels a send-back names against the card's stored checks; null when it names none. */
    Plan prepare(Card card, ReviewReturns.Request request) {
        if (request == null || !request.namesHoldoutFailures()) {
            return null;
        }
        if (!quality.holdoutEnabled(card.projectId())) {
            throw OfficiumException.conflict("holdout_checks_disabled",
                    "This project has holdout checks off: drop `holdoutFailures`");
        }
        List<String> stored = quality.holdoutChecksOf(card.projectId(), card.id()).stream().map(HoldoutCheck::label)
                .toList();
        List<String> failed = request.holdoutFailures().stream().map(label -> label.strip().toUpperCase(Locale.ROOT))
                .distinct().toList();
        List<String> unknown = failed.stream().filter(label -> !stored.contains(label)).toList();
        if (!unknown.isEmpty()) {
            throw OfficiumException.badRequest("holdout_verdict_incomplete",
                    "The card has no holdout check " + String.join(", ", unknown) + "; its labels are "
                            + String.join(", ", stored));
        }
        return new Plan(failed, request.visibleCriteriaMet());
    }

    /** Writes the verdict rows of the exit {@code before} to {@code moved}; a send-back's id is {@code sendBackId}. */
    void record(Card before, Card moved, Plan plan, UUID sendBackId, Actor actor, Instant now) {
        if (before.status() != Status.REVIEW) {
            return;
        }
        List<HoldoutCheck> checks = quality.holdoutChecksOf(before.projectId(), before.id());
        if (checks.isEmpty()) {
            return;
        }
        boolean approval = ReviewQuality.isApproval(before.status(), moved.status());
        List<HoldoutVerdict> rows = new ArrayList<>();
        UUID exit = sendBackId == null ? UUID.randomUUID() : sendBackId;
        ExitKind kind = approval ? ExitKind.APPROVAL : ExitKind.SEND_BACK;
        List<HoldoutContract.Answer> answers = approval ? approvalAnswers(before) : List.of();
        for (HoldoutCheck check : checks) {
            String verdict = verdict(check.label(), approval, plan, answers);
            if (verdict != null) {
                rows.add(new HoldoutVerdict(UUID.randomUUID(), before.projectId(), before.id(), exit, kind,
                        check.id(), check.label(), verdict, plan == null ? null : plan.visibleCriteriaMet(), actor,
                        now));
            }
        }
        quality.holdout().insertVerdicts(rows);
    }

    private static String verdict(String label, boolean approval, Plan plan, List<HoldoutContract.Answer> answers) {
        if (approval) {
            return answers.stream().filter(a -> a.label().equals(label)).map(HoldoutContract.Answer::verdict)
                    .findFirst().orElse(null);
        }
        return plan == null ? null : plan.failed().contains(label) ? "fail" : "not verified";
    }

    private List<HoldoutContract.Answer> approvalAnswers(Card card) {
        String answered = null;
        for (CardComment comment : comments.listByCard(card.id())) {
            if (!HoldoutContract.answers(comment.text()).isEmpty()) {
                answered = comment.text();
            }
        }
        return answered == null ? List.of() : HoldoutContract.answers(answered);
    }
}
