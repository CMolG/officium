package com.javadaba.contexts.officium.domain;

/** A published page handed to the AI as evidence for one question (JAVA-812); {@code anchor} is its best section, if the meaning search found one (JAVA-1669). */
public record DocSource(String path, String title, String text, String anchor) {

    public DocSource(String path, String title, String text) {
        this(path, title, text, null);
    }
}
