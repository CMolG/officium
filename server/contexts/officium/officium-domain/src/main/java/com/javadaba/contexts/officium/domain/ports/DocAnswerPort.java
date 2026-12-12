package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.DocSource;

import java.util.List;

/** The AI that reads some pages and answers a question about them (JAVA-812). */
public interface DocAnswerPort {

    /** The model's draft; a null {@code text} when the pages do not say. Throws {@code ai_unavailable} when the provider fails. */
    Draft answer(String question, List<DocSource> sources);

    /** What came back, with what it cost: the model, the tokens and the dollars, for the usage record. */
    record Draft(String text, List<String> cited, String model, int tokensIn, int tokensOut, double costUsd) {

        public Draft(String text, List<String> cited) {
            this(text, cited, null, 0, 0, 0d);
        }

        public static Draft none() {
            return new Draft(null, List.of());
        }
    }
}
