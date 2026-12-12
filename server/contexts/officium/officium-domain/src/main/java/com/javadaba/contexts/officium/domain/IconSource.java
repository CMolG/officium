package com.javadaba.contexts.officium.domain;

/** Who chose a documentation node's icon and colour (JAVA-1767): a person's choice is never overwritten. */
public enum IconSource {
    PERSON("person"), RULES("rules");

    private final String wire;

    IconSource(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return wire;
    }

    public static IconSource fromWire(String value) {
        return value == null
                ? null
                : java.util.Arrays.stream(values()).filter(s -> s.wire.equals(value)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Unknown icon source: " + value));
    }
}
