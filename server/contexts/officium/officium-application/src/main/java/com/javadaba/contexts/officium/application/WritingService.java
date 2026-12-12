package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.DocLint.Finding;
import com.javadaba.contexts.officium.domain.writing.WritingCheck;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/**
 * The writing checker as the project sees it (JAVA-1830): findings only when the project turned the {@code writing}
 * quality feature on, and the term store is read only then. The caller has already passed its access check.
 */
@ApplicationScoped
public class WritingService {

    private final QualitySettingsService settings;
    private final TermService terms;

    @Inject
    public WritingService(QualitySettingsService settings, TermService terms) {
        this.settings = settings;
        this.terms = terms;
    }

    public boolean enabled(UUID projectId) {
        return settings.effective(projectId).writing().enabled();
    }

    /** The warnings for {@code text}, empty when the project's checker is off. */
    public List<Finding> findings(UUID projectId, String text) {
        if (projectId == null || text == null || !enabled(projectId)) {
            return List.of();
        }
        List<WritingCheck.TermNames> names = terms.all(projectId).stream()
                .map(t -> new WritingCheck.TermNames(t.canonical(), t.synonyms())).toList();
        return WritingCheck.check(text, names);
    }
}
