package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Actor;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.DocFrontmatterRefusedException;
import com.javadaba.contexts.officium.domain.DocLint;
import com.javadaba.contexts.officium.domain.DocLintVocabulary;
import com.javadaba.contexts.officium.domain.DocSettings;
import com.javadaba.contexts.officium.domain.ports.DocHistoryRepository;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The refusal of JAVA-2244: with the project's agent frontmatter on {@code refuse}, an agent's page without
 * frontmatter, missing a required field or using a tag outside the vocabulary is not written. A person's write,
 * and a project on {@code warn} (the default), are never touched: those findings stay warnings.
 */
final class DocFrontmatterGuard {

    private static final Set<String> REFUSED = Set.of("frontmatter.missing", "frontmatter.required",
            "frontmatter.tag-vocabulary");

    private DocFrontmatterGuard() {
    }

    /** Reads the project's settings only for an agent writing a body: a person's write costs nothing here. */
    static void check(DocHistoryRepository history, UUID projectId, Actor actor, String body) {
        if (actor.kind() != ActorKind.AGENT || body == null) {
            return;
        }
        DocSettings settings = history.settings(projectId);
        if (!settings.policy().refuses()) {
            return;
        }
        List<DocLint.Finding> refused = DocLintVocabulary.lint(body, settings.policy()).stream()
                .filter(finding -> REFUSED.contains(finding.rule())).toList();
        if (!refused.isEmpty()) {
            throw new DocFrontmatterRefusedException(refused);
        }
    }
}
