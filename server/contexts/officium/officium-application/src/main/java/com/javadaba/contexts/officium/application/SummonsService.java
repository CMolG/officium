package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.application.AccountSignals.SummonsSignal;
import com.javadaba.contexts.officium.application.backlog.RestrictedCardFilter;
import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.Summons;
import com.javadaba.contexts.officium.domain.SummonsItem;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.SummonsInbox;
import com.javadaba.contexts.officium.domain.ports.SummonsRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * JAVA-1145: bothering the person enough to answer what their agents wait on. An agent calls
 * {@link #send} as often as it likes (every minute is fine): the server decides, in order, to close
 * the summons (nothing pending), to start a new round (a first one, a new item, a snooze that ended,
 * an agent asking again after {@link #ASKING} of silence, or 15 minutes unanswered with Officium
 * visible nowhere), or to do nothing. A round is pushed to the account's open tabs; the answer says
 * whether a device was open to receive it. A summons no agent keeps asking for stops showing.
 */
@ApplicationScoped
public class SummonsService {

    static final Duration SNOOZE = Duration.ofMinutes(15);
    static final Duration RESEND_AFTER = Duration.ofMinutes(15);
    /**
     * How long a summons stays on screen after its agent last asked. The autoloop's liaison asks every
     * minute; past this, nobody is waiting on the answer any more, so its toasts must not keep showing.
     */
    static final Duration ASKING = Duration.ofMinutes(5);
    /** The longest title an inbox entry carries. */
    static final int MAX_ENTRY_TITLE = 200;
    /** Why a round closed because no autoloop of the account is running on its project any more. */
    static final String STOPPED = "autoloop_stopped";

    private final SummonsRepository summons;
    private final ProjectAccessGuard guard;
    private final PresenceService presence;
    private final ActivityPublisher activity;
    private final AccountSignals signals;
    private final SummonsInbox inbox;
    private final CardRepository cards;
    private final RestrictedCardFilter readable;
    private final AutoloopService autoloops;
    private final Clock clock;

    @Inject
    public SummonsService(SummonsRepository summons, ProjectAccessGuard guard, PresenceService presence,
            ActivityPublisher activity, AccountSignals signals, SummonsInbox inbox, CardRepository cards,
            RestrictedCardFilter readable, AutoloopService autoloops) {
        this(summons, guard, presence, activity, signals, inbox, cards, readable, autoloops, Clock.systemUTC());
    }

    SummonsService(SummonsRepository summons, ProjectAccessGuard guard, PresenceService presence,
            ActivityPublisher activity, AccountSignals signals, SummonsInbox inbox, CardRepository cards,
            RestrictedCardFilter readable, AutoloopService autoloops,
            Clock clock) {
        this.autoloops = autoloops;
        this.cards = cards;
        this.readable = readable;
        this.summons = summons;
        this.guard = guard;
        this.presence = presence;
        this.activity = activity;
        this.signals = signals;
        this.inbox = inbox;
        this.clock = clock;
    }

    /** {@code state}: {@code closed}, {@code none}, {@code no_autoloop}, {@code delivered}, {@code open} or {@code unchanged}. */
    public record SendResult(String state, SummonsView summons, String openPath) {
    }

    /** The round as the person and their agents see it. {@code canAnswer} is false for a viewer. */
    public record SummonsView(UUID id, UUID projectId, int round, List<SummonsItem> items, Instant summonedAt,
            String summonedBy, boolean delivered, Instant shownAt, Instant seenAt, Instant snoozedUntil,
            boolean canAnswer) {
    }

    public SendResult send(UUID accountId, UUID projectId, String machine, Actor actor) {
        guard.requireAccess(projectId, accountId);
        Instant now = Instant.now(clock);
        List<SummonsItem> pending = pending(projectId, accountId);
        Optional<Summons> open = summons.findOpen(accountId, projectId);
        if (!autoloops.running(accountId, projectId)) {
            // A summons is an autoloop blocked on the person (JAVA-1534): with none running there is nobody to wake them for.
            open.ifPresent(round -> close(round, now, STOPPED));
            return new SendResult("no_autoloop", null, null);
        }
        if (pending.isEmpty()) {
            open.ifPresent(round -> close(round, now, "nothing_pending"));
            return new SendResult(open.isPresent() ? "closed" : "none", null, null);
        }
        List<String> ids = pending.stream().map(SummonsItem::id).toList();
        if (open.isPresent() && !startsRound(open.get(), ids, now)) {
            return unchanged(open.get(), ids, pending, accountId, now);
        }
        boolean delivered = presence.read(accountId).open();
        Summons round = open.map(s -> s.nextRound(ids, now, machine, delivered)).orElseGet(() -> new Summons(
                UUID.randomUUID(), projectId, accountId, ids, 1, now, machine, delivered, null, null, null, null,
                null, now));
        if (open.isPresent()) {
            summons.save(round);
        } else if (!summons.openFirst(round)) {
            // Another send of this account got the first round in first: answer as if it had been open all along.
            return summons.findOpen(accountId, projectId)
                    .map(won -> unchanged(won, ids, pending, accountId, now))
                    .orElseGet(() -> new SendResult("none", null, null));
        }
        open.ifPresent(previous -> withdraw(previous, ids));
        // A dedupe key replaces only an unread twin, so a read entry of a pending item would be left beside the new one.
        inbox.retract(accountId, ids);
        inbox.publish(accountId, pending.stream().map(item -> new SummonsInbox.Entry(item.id(), entryTitle(item),
                openPath(round))).toList());
        String text = "Summoned the person to answer, round " + round.round()
                + (delivered ? "" : " (Officium is open on none of their devices)");
        record(pending, projectId, actor, "card.summons", text, now);
        signals.publish(accountId, new SummonsSignal(round.id().toString(), projectId, round.round(), "round"));
        return new SendResult(delivered ? "delivered" : "open", view(round, pending, accountId),
                delivered ? null : openPath(round));
    }

    private SendResult unchanged(Summons open, List<String> ids, List<SummonsItem> pending, UUID accountId,
            Instant now) {
        Summons asked = open.asked(now);
        summons.asked(open.id(), now);
        withdraw(asked, ids);
        return new SendResult("unchanged", view(asked, pending, accountId), null);
    }

    /**
     * The account's open summons across projects, each with what is still pending. A drained one is left
     * out, and so is one no agent has asked for within {@link #ASKING}: the summons is an agent asking now.
     * A round in a project the account can no longer see is closed (JAVA-1150), so it never breaks the read.
     */
    public List<SummonsView> current(UUID accountId) {
        Instant now = Instant.now(clock);
        List<SummonsView> shown = new ArrayList<>();
        for (Summons round : summons.openFor(accountId)) {
            if (!autoloops.running(accountId, round.projectId())) {
                close(round, now, STOPPED);
                continue;
            }
            if (!asking(round, now)) {
                withdraw(round, List.of());
                continue;
            }
            if (!guard.hasAccess(round.projectId(), accountId)) {
                close(round, now, "access_lost");
                continue;
            }
            List<SummonsItem> pending = pending(round.projectId(), accountId);
            withdraw(round, pending.stream().map(SummonsItem::id).toList());
            SummonsView view = view(round, pending, accountId);
            if (!view.items().isEmpty()) {
                shown.add(view);
            }
        }
        return shown;
    }

    public Optional<SummonsView> get(UUID accountId, UUID projectId) {
        guard.requireAccess(projectId, accountId);
        Optional<Summons> open = summons.findOpen(accountId, projectId);
        if (open.isPresent() && !autoloops.running(accountId, projectId)) {
            close(open.get(), Instant.now(clock), STOPPED);
            return Optional.empty();
        }
        return open
                .map(round -> view(round, pending(projectId, accountId), accountId));
    }

    /** The summons was shown; {@code seen} when its tab was visible and focused. History on the first seen only. */
    public SummonsView shown(UUID accountId, UUID summonsId, boolean seen, Actor actor) {
        Summons round = require(accountId, summonsId);
        Instant now = Instant.now(clock);
        Summons next = round.shown(now, seen);
        summons.save(next);
        List<SummonsItem> pending = pending(round.projectId(), accountId);
        if (next.seenAt() != null && round.seenAt() == null) {
            record(pending, round.projectId(), actor, "card.summons.seen",
                    "Saw the summons, round " + round.round(), now);
        }
        return view(next, pending, accountId);
    }

    public SummonsView snooze(UUID accountId, UUID summonsId, Actor actor) {
        Summons round = require(accountId, summonsId);
        Instant now = Instant.now(clock);
        Summons next = round.snoozed(now.plus(SNOOZE));
        summons.save(next);
        List<SummonsItem> pending = pending(round.projectId(), accountId);
        record(pending, round.projectId(), actor, "card.summons.snoozed",
                "Asked to be reminded in 15 minutes, round " + round.round(), now);
        signals.publish(accountId, new SummonsSignal(round.id().toString(), round.projectId(), round.round(),
                "snoozed"));
        return view(next, pending, accountId);
    }

    private static boolean asking(Summons round, Instant now) {
        return round.askedAt().plus(ASKING).isAfter(now);
    }

    private boolean startsRound(Summons round, List<String> pendingIds, Instant now) {
        // An agent asking again after the summons went quiet is a new round, pushed to the open tabs.
        if (!round.itemIds().containsAll(pendingIds) || !asking(round, now)) {
            return true;
        }
        if (round.snoozedUntil() != null) {
            return !round.snoozedAt(now);
        }
        return !round.summonedAt().plus(RESEND_AFTER).isAfter(now) && !presence.read(round.accountId()).visible();
    }

    /**
     * Retracts from the inbox the items the round covered that are no longer pending. A read reconciles
     * the inbox this way too, so it is idempotent: the same body whether or not anything was withdrawn.
     */
    private void withdraw(Summons round, List<String> pendingIds) {
        List<String> left = round.itemIds().stream().filter(id -> !pendingIds.contains(id)).toList();
        if (!left.isEmpty()) {
            inbox.retract(round.accountId(), left);
        }
    }

    /** The inbox line for an item: its card's key and what it asks, cut to fit. */
    private static String entryTitle(SummonsItem item) {
        String title = item.cardKey() + " · " + Objects.toString(item.action() != null
                ? item.action()
                : item.cardTitle(), "");
        return title.length() > MAX_ENTRY_TITLE ? title.substring(0, MAX_ENTRY_TITLE) : title;
    }

    private void close(Summons round, Instant now, String reason) {
        withdraw(round, List.of());
        summons.save(round.closed(now, reason));
        signals.publish(round.accountId(), new SummonsSignal(round.id().toString(), round.projectId(), round.round(),
                "closed"));
    }

    private void record(List<SummonsItem> items, UUID projectId, Actor actor, String operation, String text,
            Instant now) {
        for (SummonsItem item : items) {
            activity.record(projectId, item.cardId(), item.cardKey(), actor, operation, text, now);
        }
    }

    private Summons require(UUID accountId, UUID summonsId) {
        return summons.find(summonsId).filter(s -> s.accountId().equals(accountId) && s.closedAt() == null)
                .orElseThrow(() -> OfficiumException.notFound("summons_not_found", "No open summons " + summonsId));
    }

    /** What the account is pending on; a viewer is left out of a restricted security card (card://JAVA-871). */
    private List<SummonsItem> pending(UUID projectId, UUID accountId) {
        List<SummonsItem> items = summons.pending(projectId, accountId);
        if (canAnswer(projectId, accountId)) {
            return items;
        }
        return items.stream().filter(item -> cards.findById(projectId, item.cardId())
                .map(card -> !readable.hiddenKeys(Role.VIEWER, List.of(card)).contains(card.key())).orElse(false))
                .toList();
    }

    private boolean canAnswer(UUID projectId, UUID accountId) {
        try {
            guard.requireAtLeast(projectId, accountId, Role.EDITOR);
            return true;
        } catch (OfficiumException viewer) {
            return false;
        }
    }

    private SummonsView view(Summons round, List<SummonsItem> pending, UUID accountId) {
        boolean canAnswer = canAnswer(round.projectId(), accountId);
        return new SummonsView(round.id(), round.projectId(), round.round(), pending, round.summonedAt(),
                round.summonedBy(), round.delivered(), round.shownAt(), round.seenAt(), round.snoozedUntil(),
                canAnswer);
    }

    private static String openPath(Summons round) {
        return "/officium/app?view=summons&projectId=" + round.projectId() + "&summons=" + round.id();
    }
}
