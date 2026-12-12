package com.javadaba.contexts.officium.domain;

import java.util.Arrays;

/**
 * Who writes the workflow of a card that enters Refine with none (card://JAVA-2187): {@code session}, the default, is a
 * workflow session on the matrix's workflow cell; {@code server} drafts it from the matrix, no model.
 */
public enum WorkflowAuthor {
    SESSION("session"), SERVER("server");

    private final String wire;

    WorkflowAuthor(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return wire;
    }

    /** A blank value is null: the client did not say, and the stored value stays. */
    public static WorkflowAuthor fromWire(String wire) {
        if (wire == null || wire.isBlank()) {
            return null;
        }
        return Arrays.stream(values()).filter(author -> author.wire.equals(wire.strip())).findFirst()
                .orElseThrow(() -> ExecutionMode.invalid("workflowAuthor", "workflowAuthor is session or server."));
    }
}
