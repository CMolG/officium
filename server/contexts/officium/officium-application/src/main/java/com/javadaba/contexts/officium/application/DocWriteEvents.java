package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.DocPage;
import java.time.Instant;

/** Published writes notify readers only after their persistence succeeds. */
final class DocWriteEvents {
    private final ActivityPublisher activity;
    DocWriteEvents(ActivityPublisher activity) {
        this.activity = activity;
    }
    void record(DocPage page, Actor actor, String operation, String verb, Instant at, Integer version) {
        if (!page.lifecycle().published()) {
            return;
        }
        activity.record(page.projectId(), null, null, actor, operation, "Page \"" + page.path() + "\" " + verb, at);
        announce(page, actor, at, version);
    }

    /** Readers of a published page hear of every write, an autosave inside a session included. */
    void announce(DocPage page, Actor actor, Instant at, Integer version) {
        if (page.lifecycle().published()) {
            activity.publishDoc("doc.changed", page.projectId(), page.path(), version, actor, at);
        }
    }

}
