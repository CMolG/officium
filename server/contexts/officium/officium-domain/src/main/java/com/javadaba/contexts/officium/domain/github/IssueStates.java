package com.javadaba.contexts.officium.domain.github;

import com.javadaba.contexts.officium.domain.Status;

import java.util.ArrayList;
import java.util.List;

/**
 * What a card's phase says on its GitHub issue (JAVA-2158): one state per phase a reporter cares
 * about, the label that shows it, the comment that announces it, and whether it closes the issue.
 */
public final class IssueStates {

    public static final String QUEUED = "queued";
    public static final String DOING = "doing";
    public static final String REVIEW = "review";
    public static final String COMPLETED = "completed";
    public static final String REJECTED = "rejected";
    /** Appended to a phase's state while a person's card blocks the card (the {@code officium:needs-you} label). */
    public static final String NEEDS_YOU = "+needs-you";

    private IssueStates() {
    }

    /** Refine and to do are queued; doing and ready are doing; review and deploy are review. */
    public static String of(Status status) {
        return switch (status) {
            case REFINE, TODO -> QUEUED;
            case DOING, READY -> DOING;
            case REVIEW, DEPLOY -> REVIEW;
            case DONE -> COMPLETED;
            case REJECTED -> REJECTED;
        };
    }

    /** {@link #of(Status)}, plus {@link #NEEDS_YOU} while a person's card blocks a card that is still open. */
    public static String of(Status status, boolean waitingOnPerson) {
        String phase = of(status);
        boolean open = !COMPLETED.equals(phase) && !REJECTED.equals(phase);
        return waitingOnPerson && open ? phase + NEEDS_YOU : phase;
    }

    private static String phase(String state) {
        return state.endsWith(NEEDS_YOU) ? state.substring(0, state.length() - NEEDS_YOU.length()) : state;
    }

    /** The {@code officium:*} labels the issue should carry exactly; none while queued or closed. */
    public static List<String> labels(String state) {
        List<String> labels = new ArrayList<>(switch (phase(state)) {
            case DOING -> List.of("officium:doing");
            case REVIEW -> List.of("officium:review");
            default -> List.of();
        });
        if (state.endsWith(NEEDS_YOU)) {
            labels.add("officium:needs-you");
        }
        return labels;
    }

    public static String comment(String state, String cardKey) {
        if (state.endsWith(NEEDS_YOU)) {
            return cardKey + " is waiting on a person's answer.";
        }
        return switch (state) {
            case QUEUED -> "Officium is tracking this as " + cardKey + ".";
            case DOING -> cardKey + " is being worked on.";
            case REVIEW -> cardKey + " is in review.";
            case COMPLETED -> cardKey + " is done and shipped.";
            default -> cardKey + " was rejected, so this issue is closed as not planned.";
        };
    }

    /** {@code completed}, {@code not_planned}, or null when the issue stays open. */
    public static String closeReason(String state) {
        return switch (phase(state)) {
            case COMPLETED -> "completed";
            case REJECTED -> "not_planned";
            default -> null;
        };
    }
}
