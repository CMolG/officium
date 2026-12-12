package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.*;
import com.javadaba.contexts.officium.domain.ports.DocPageRepository;
import com.javadaba.contexts.officium.domain.ports.DocHistoryRepository;
import java.time.Instant;
import java.util.UUID;

/** Prepares the reciprocal edit before either page is persisted. */
final class DocDecisionWrites {
    private DocDecisionWrites() {
    }

    static DocPage predecessor(DocPageRepository docs, DocPage before, DocPage edited, UUID account,
            Actor actor, Instant now) {
        DocDecision.requireEdit(before, edited);
        String path = DocDecision.predecessor(edited);
        if (!DocDecision.accepting(before, edited) || path == null) {
            return null;
        }
        if (edited.path().equals(path)) {
            throw OfficiumException.conflict("decision_predecessor_ineligible", "A decision cannot replace itself.");
        }
        DocPage current = docs.find(edited.projectId(), path).filter(p -> p.visibleTo(account))
                .orElseThrow(() -> OfficiumException.notFound("decision_predecessor_not_found",
                        "No visible predecessor at \"" + path + "\". Check its path and access."));
        DocDecision.requirePredecessor(current, edited);
        return current.edited(null, DocDecision.superseded(current, edited.path()), actor, now);
    }

    static DocHistoryRepository.SaveResult save(DocPageRepository docs, DocHistoryRepository history,
            StorageQuotaService quota, DocPage page, int expectedVersion, DocPage predecessor,
            Project project, Actor actor, Instant now, DocWriteEvents events, DocSubscriptionNotifier subscribers) {
        DocPage before = docs.find(project.id(), predecessor.path()).orElseThrow(DocDecisionWrites::conflict);
        long delta = page.bytes() + predecessor.bytes() - before.bytes();
        if (expectedVersion != 0) {
            delta -= docs.find(project.id(), page.path()).orElseThrow(DocDecisionWrites::conflict).bytes();
        }
        quota.requireRoom(project, delta);
        var saved = history.saveDecisionPair(page, expectedVersion, predecessor,
                Math.max(0, quota.roomLeft(project) - Math.max(0, delta)),
                history.settings(project.id()).historyDays(), now);
        if (!saved.updated()) {
            throw DocDecisionWrites.conflict();
        }
        events.record(predecessor, actor, "doc.superseded", "superseded", now, predecessor.version());
        if (subscribers != null) {
            subscribers.edited(predecessor, actor, before.body());
        }
        return saved;
    }

    static OfficiumException conflict() {
        return OfficiumException.conflict("decision_save_conflict",
                "A decision moved or changed during acceptance. Read both pages before retrying.");
    }
}
