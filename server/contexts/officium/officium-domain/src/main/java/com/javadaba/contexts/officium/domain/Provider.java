package com.javadaba.contexts.officium.domain;

import java.util.List;

/**
 * Where a run config runs (JAVA-2227): {@code claude-code}, {@code codex}, {@code local}. {@code efforts} are the
 * reasoning levels the provider takes, empty for one with no effort control.
 */
public record Provider(String id, String label, List<String> efforts) {

    public static final String CLAUDE_CODE = "claude-code";

    public Provider {
        efforts = List.copyOf(efforts);
    }
}
