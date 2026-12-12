package com.javadaba.contexts.officium.domain;

/** The per-project switch of the writing checker (card://JAVA-1830): off until the owner turns it on. */
public record WritingSettings(boolean enabled) {

    public static final WritingSettings DEFAULTS = new WritingSettings(false);

    /** The switch a project stored, or the default when it stores none. */
    public static WritingSettings of(Boolean enabled) {
        return enabled == null ? DEFAULTS : new WritingSettings(enabled);
    }
}
