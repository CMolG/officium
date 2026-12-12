package com.javadaba.contexts.officium.application;

import java.util.List;
import java.util.UUID;

/**
 * What a caller may do with a card right now, read from the same contracts a write meets (card://JAVA-2602): the
 * project it is in, the version a write must send as {@code expectedVersion}, each status it could move to with what
 * stands in the way and what that move must carry, and the caller's own preconditions. 245 of 2,822 MCP refusals in
 * Nov 16-22 were a write without its version, and 647 a contract an agent learned of only by being refused.
 */
public record CardContractView(UUID projectId, int expectedVersion, List<Transition> transitions,
        Preconditions preconditions) {

    /**
     * One status the card could move to. {@code allowed}: no contract refuses it for this caller now. {@code unmet}:
     * each refusal's code and message, in the order the move would meet them. {@code requires}: the params the move
     * must carry beyond {@code projectId} and the card.
     */
    public record Transition(String to, boolean allowed, List<Refusal> unmet, List<String> requires) {
    }

    /** A contract the move would not meet: its error code and what it says is missing. */
    public record Refusal(String code, String message) {
    }

    /** Named conditions on the caller and the card, each met or not. */
    public record Preconditions(List<String> met, List<String> unmet) {
    }
}
