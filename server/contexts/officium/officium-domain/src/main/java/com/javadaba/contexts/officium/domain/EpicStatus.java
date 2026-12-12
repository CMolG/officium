package com.javadaba.contexts.officium.domain;

import java.util.List;
import java.util.Optional;

/**
 * An epic's status follows its checkpoints' (card://JAVA-379), as its category contract says: an epic is never worked
 * itself, so the only honest place for it on the board is where its checkpoints are, and it has no Review of its own
 * (owner, 2026-11-13, card://JAVA-2184). The children are {@link EpicChildren}'s; a child is open until it is
 * {@link Status#closed() closed} (done or rejected). A rejected child is discarded work, so it never pulls its epic
 * anywhere (card://JAVA-1415), and a rejection never cascades from an epic to its children.
 */
public final class EpicStatus {

    private static final int HOLDERS_SHOWN = 5;

    private EpicStatus() {
    }

    /**
     * Where an epic with these children sits. No children, or only rejected ones: {@code refine} (JAVA-292), to be
     * planned again or rejected. Every kept child done: {@code done}. Every one in deploy or done: {@code deploy}.
     * Otherwise {@code doing} once any has started ({@code doing} or later), else {@code todo}.
     */
    public static Status derive(List<Status> children) {
        List<Status> kept = children.stream().filter(s -> s != Status.REJECTED).toList();
        if (kept.isEmpty()) {
            return Status.REFINE;
        }
        if (kept.stream().allMatch(s -> s == Status.DONE)) {
            return Status.DONE;
        }
        if (kept.stream().allMatch(Status::finished)) {
            return Status.DEPLOY;
        }
        return kept.stream().anyMatch(s -> s.compareTo(Status.DOING) >= 0) ? Status.DOING : Status.TODO;
    }

    /**
     * The status an epic now in {@code current} has to take, or empty when it stays. An epic a person closed (done or
     * rejected) is left alone while none of its children is open: losing its last child, or having the rest
     * rejected, does not reopen what shipped or was discarded. A child reopened later re-derives it.
     */
    public static Optional<Status> follow(Status current, List<Status> children) {
        if (current.closed() && children.stream().allMatch(Status::closed)) {
            return Optional.empty();
        }
        Status derived = derive(children);
        return derived == current ? Optional.empty() : Optional.of(derived);
    }

    /**
     * A person's move of {@code epic}, its children taken from {@code project}: the childless rule first
     * ({@link CardRules#requireMovable}), then {@link #requireManualMove(Status, List, Status)}, whose refusal here
     * names the checkpoints that hold the epic.
     */
    public static void requireManualMove(Card epic, List<Card> project, Status target) {
        List<Card> children = EpicChildren.byEpic(project).getOrDefault(epic.key(), List.of());
        List<Status> statuses = children.stream().map(Card::status).toList();
        CardRules.requireMovable(epic.category(), children.size(), target);
        requireManualMove(epic.status(), statuses, target, holders(children));
    }

    /**
     * A person's move of an epic now in {@code current}: refused while it has open children, unless it is a
     * rejection once none is open; and otherwise refused unless it is where {@link #derive} puts the epic. A childless
     * epic keeps JAVA-292's rule ({@link CardRules#requireMovable}), and a rejected one reopens in refine
     * ({@link RejectionRules}), where it follows its children again.
     */
    public static void requireManualMove(Status current, List<Status> children, Status target) {
        requireManualMove(current, children, target, "");
    }

    private static void requireManualMove(Status current, List<Status> children, Status target, String holders) {
        if (children.isEmpty() || current == Status.REJECTED) {
            return;
        }
        long open = children.stream().filter(s -> !s.closed()).count();
        if (open > 0 && target == Status.REJECTED) {
            throw OfficiumException.conflict("epic_children_open", "An epic is rejected once none of its children "
                    + "is open: finish or reject its " + open + " open " + (open == 1 ? "child" : "children")
                    + " first");
        }
        if (target == Status.DONE && open > 0) {
            throw OfficiumException.conflict("epic_children_open", "An epic closes when its children do: "
                    + open + " of its " + children.size() + (children.size() == 1 ? " child" : " children")
                    + (open == 1 ? " is" : " are") + " still open" + holders);
        }
        Status derived = derive(children);
        if (target != Status.REJECTED && target != derived) {
            throw OfficiumException.conflict("epic_status_derived", "An epic's status follows its checkpoints: it is "
                    + derived.wire() + " now, Deploy once every one is in Deploy or Done, Done once all are Done, "
                    + "and it has no Review of its own" + holders);
        }
    }

    /** {@code " (held by KEY (status), ...)"} for the checkpoints that keep the epic where it is, or empty. */
    private static String holders(List<Card> children) {
        List<Status> statuses = children.stream().map(Card::status).toList();
        Status derived = derive(statuses);
        List<String> held = children.stream().filter(c -> c.status() != Status.REJECTED)
                .filter(c -> derived == Status.DEPLOY ? c.status() == Status.DEPLOY : !c.status().finished())
                .filter(c -> derived != Status.DONE)
                .map(c -> c.key() + " (" + c.status().wire() + ")").toList();
        if (held.isEmpty()) {
            return "";
        }
        String shown = String.join(", ", held.subList(0, Math.min(HOLDERS_SHOWN, held.size())));
        return ": held by " + shown
                + (held.size() > HOLDERS_SHOWN ? " and " + (held.size() - HOLDERS_SHOWN) + " more" : "");
    }
}
