package com.javadaba.apps.local.standins;

import com.javadaba.contexts.officium.domain.DocAnswers;
import com.javadaba.contexts.officium.domain.DocSource;
import com.javadaba.contexts.officium.domain.ports.DocAnswerPort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

/** Officium Local ships no AI provider, so answering a question about the pages is always unavailable (503 ai_unavailable). */
@ApplicationScoped
public class LocalDocAnswers implements DocAnswerPort {

    @Override
    public Draft answer(String question, List<DocSource> sources) {
        throw DocAnswers.unavailable();
    }
}
