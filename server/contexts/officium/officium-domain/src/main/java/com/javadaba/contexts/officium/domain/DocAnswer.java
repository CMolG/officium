package com.javadaba.contexts.officium.domain;

import java.util.List;
import java.util.UUID;

/**
 * What the AI answered to a question about a project's pages (JAVA-812): the text and the pages it rests
 * on. A {@code noAnswer} carries neither: the pages do not say, and the caller does not count it.
 */
public record DocAnswer(UUID id, String answer, List<Citation> citations, boolean noAnswer) {

    /** A page the answer cites, with the anchor of the section that matched when known. */
    public record Citation(String path, String title, String section) {

        public Citation(String path, String title) {
            this(path, title, null);
        }
    }

    public static DocAnswer of(UUID id, String answer, List<Citation> citations) {
        return new DocAnswer(id, answer, List.copyOf(citations), false);
    }

    public static DocAnswer none() {
        return new DocAnswer(null, null, List.of(), true);
    }
}
