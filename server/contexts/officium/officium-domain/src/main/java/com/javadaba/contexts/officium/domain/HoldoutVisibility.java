package com.javadaba.contexts.officium.domain;

/**
 * Who reads a card's holdout checks (card://JAVA-2156), decided here and nowhere else. The server never knows the role
 * of a session when it reads, so the rule is by actor kind and the card's status: an AGENT reading a card in To do or
 * In progress (the action phase) gets nothing; a person always does, and an agent does in every other status. The
 * mechanism defends against an agent fitting its work to the checks it is handed, not against an adversary.
 */
public final class HoldoutVisibility {

    private HoldoutVisibility() {
    }

    public static boolean visible(ActorKind reader, Status status) {
        if (reader == ActorKind.PERSON) {
            return true;
        }
        return status != Status.TODO && status != Status.DOING;
    }

    /** Whether {@code writer} may write the checks of a card in {@code status}: a person any time, an agent only in Refine. */
    public static boolean writable(ActorKind writer, Status status) {
        return writer == ActorKind.PERSON || status == Status.REFINE;
    }
}
