package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.DocNode;
import com.javadaba.contexts.officium.domain.DocPage;
import com.javadaba.contexts.officium.domain.DocStars.Target;
import com.javadaba.contexts.officium.domain.DocSubscription.Reason;
import com.javadaba.contexts.officium.domain.ports.DocNodeRepository;
import com.javadaba.contexts.officium.domain.ports.DocSubscriptionInbox;
import com.javadaba.contexts.officium.domain.ports.DocSubscriptionInbox.Notice;
import com.javadaba.contexts.officium.domain.ports.DocSubscriptionMetrics;
import com.javadaba.contexts.officium.domain.ports.DocSubscriptionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells the people subscribed to a page, or to any collection above it, that it changed (JAVA-814). One unread
 * item per page and kind: the inbox's {@code dedupeKey} replaces a still-unread twin, so ten edits are one
 * digest. The author never hears about their own change, a person who can no longer read the page never hears
 * at all, a {@code member://} mention subscribes the member it names, and a failed notice never fails the write
 * it follows. Logs name the page by id, never by path or content.
 */
@ApplicationScoped
public class DocSubscriptionNotifier {

    static final String UPDATED = "doc-updated";
    static final String COMMENTED = "doc-commented";
    static final String MENTIONED = "doc-mention";
    private static final String NO_ACCESS = "no_access";
    private static final String PUBLISH_FAILED = "publish_failed";

    private static final Logger LOG = Logger.getLogger(DocSubscriptionNotifier.class.getName());
    private static final Pattern MENTION = Pattern
            .compile("member://([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})");

    private final DocSubscriptionRepository subscriptions;
    private final DocSubscriptionInbox inbox;
    private final DocNodeRepository nodes;
    private final DocSubscriptionService service;
    private final ProjectAccessGuard guard;
    private final DocSubscriptionMetrics metrics;

    @Inject
    public DocSubscriptionNotifier(DocSubscriptionRepository subscriptions, DocSubscriptionInbox inbox,
            DocNodeRepository nodes, DocSubscriptionService service, ProjectAccessGuard guard,
            DocSubscriptionMetrics metrics) {
        this.subscriptions = subscriptions;
        this.inbox = inbox;
        this.nodes = nodes;
        this.service = service;
        this.guard = guard;
        this.metrics = metrics;
    }

    /** {@code before} is the body the edit replaced, so only a mention that is new in this edit is told. */
    public void edited(DocPage page, Actor actor, String before) {
        if (!page.lifecycle().published()) {
            return;
        }
        Set<UUID> mentioned = mentions(page.body());
        mentioned.removeAll(mentions(before));
        Set<UUID> told = mention(page, actor, mentioned, page.id() + ":" + page.version());
        notify(page, actor, UPDATED, "\"" + page.title() + "\" was updated", actor.name() + " edited this page.",
                told);
    }

    /** A comment or a reply: the author follows the page from now on, then the watchers are told. */
    public void commented(DocPage page, Actor actor, boolean reply, String text, UUID commentId) {
        if (!page.lifecycle().published()) {
            return;
        }
        try {
            service.follow(page.projectId(), actor.accountId(), page.id(), reply ? Reason.REPLY : Reason.COMMENT);
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "Could not subscribe the commenter to page " + page.id(), ex);
        }
        Set<UUID> told = mention(page, actor, mentions(text), page.id() + ":" + commentId);
        notify(page, actor, COMMENTED, "New " + (reply ? "reply" : "comment") + " on \"" + page.title() + "\"",
                actor.name() + (reply ? " replied on this page." : " commented on this page."), told);
    }

    /** Subscribes and tells each member the text names; returns who was told, so the digest skips them. */
    private Set<UUID> mention(DocPage page, Actor actor, Set<UUID> mentioned, String occurrence) {
        Set<UUID> told = new LinkedHashSet<>();
        mentioned.remove(actor.accountId());
        for (UUID accountId : mentioned) {
            try {
                if (!canRead(page, accountId)) {
                    metrics.skipped(NO_ACCESS);
                    continue;
                }
                service.follow(page.projectId(), accountId, page.id(), Reason.MENTION);
                inbox.publish(accountId,
                        new Notice(MENTIONED, actor.name() + " mentioned you on \"" + page.title() + "\"",
                                actor.name() + " mentioned you on this page.", link(page),
                                MENTIONED + ":" + occurrence));
                metrics.published(MENTIONED);
                told.add(accountId);
            } catch (RuntimeException ex) {
                metrics.skipped(PUBLISH_FAILED);
                LOG.log(Level.WARNING, "Could not tell a mentioned member of page " + page.id(), ex);
            }
        }
        return told;
    }

    private void notify(DocPage page, Actor actor, String kind, String title, String body, Set<UUID> alreadyTold) {
        try {
            Set<UUID> watchers = watchers(page);
            watchers.remove(actor.accountId());
            watchers.removeAll(alreadyTold);
            for (UUID accountId : watchers) {
                tell(page, accountId, new Notice(kind, title, body, link(page), kind + ":" + page.id()));
            }
        } catch (RuntimeException ex) {
            metrics.skipped(PUBLISH_FAILED);
            LOG.log(Level.WARNING, "Could not find the subscribers of page " + page.id(), ex);
        }
    }

    /** One watcher at a time: a failing inbox costs that person their notice, never the rest of the list. */
    private void tell(DocPage page, UUID accountId, Notice notice) {
        try {
            if (canRead(page, accountId)) {
                inbox.publish(accountId, notice);
                metrics.published(notice.kind());
            } else {
                metrics.skipped(NO_ACCESS);
            }
        } catch (RuntimeException ex) {
            metrics.skipped(PUBLISH_FAILED);
            LOG.log(Level.WARNING, "Could not notify a subscriber of page " + page.id(), ex);
        }
    }

    /** The project still lets them in, and so does the page: a draft or a private page is its author's. */
    private boolean canRead(DocPage page, UUID accountId) {
        return guard.hasAccess(page.projectId(), accountId) && page.visibleTo(accountId);
    }

    private static String link(DocPage page) {
        return "/officium/app/p/" + page.projectId() + "/docs/" + page.path();
    }

    private static Set<UUID> mentions(String text) {
        Set<UUID> found = new LinkedHashSet<>();
        if (text != null) {
            Matcher matcher = MENTION.matcher(text);
            while (matcher.find()) {
                found.add(UUID.fromString(matcher.group(1)));
            }
        }
        return found;
    }

    /** The page's own watchers and those of every collection above it, nested ones included. */
    private Set<UUID> watchers(DocPage page) {
        Set<UUID> watchers = new LinkedHashSet<>(subscriptions.subscribers(page.projectId(), Target.page(page.id())));
        for (String collection : collectionsAbove(page.path())) {
            nodes.find(page.projectId(), collection).map(DocNode::id).filter(id -> id != null)
                    .ifPresent(id -> watchers.addAll(subscriptions.subscribers(page.projectId(),
                            Target.collection(id))));
        }
        return watchers;
    }

    static List<String> collectionsAbove(String path) {
        List<String> above = new ArrayList<>();
        int slash = path.indexOf('/');
        while (slash > 0) {
            above.add(path.substring(0, slash));
            slash = path.indexOf('/', slash + 1);
        }
        return above;
    }
}
