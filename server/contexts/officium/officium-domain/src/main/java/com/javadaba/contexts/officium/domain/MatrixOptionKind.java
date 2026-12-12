package com.javadaba.contexts.officium.domain;

import java.util.Arrays;

/** What a market item imported into a project's matrix is (card://JAVA-1925): a role, a mod or a step. */
public enum MatrixOptionKind {
    ROLE("role"), MOD("mod"), STEP("step");

    private final String wire;

    MatrixOptionKind(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return wire;
    }

    public static MatrixOptionKind fromWire(String value) {
        return Arrays.stream(values()).filter(kind -> kind.wire.equals(value)).findFirst()
                .orElseThrow(() -> OfficiumException.badRequest("invalid_kind",
                        "Unknown kind: " + value + ". One of: role, mod, step"));
    }
}
