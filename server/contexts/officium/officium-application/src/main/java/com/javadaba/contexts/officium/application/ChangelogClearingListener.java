package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.ports.ProjectRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Rechecks the changelog clearing card when it moves (JAVA-2212): closed with its batch unread it is reopened, closed
 * clean it makes room for the next card if entries remain. Every other card's move costs one key check.
 */
@ApplicationScoped
public class ChangelogClearingListener implements CardChangeListener {

    private final ChangelogClearing clearing;
    private final ProjectRepository projects;

    @Inject
    public ChangelogClearingListener(ChangelogClearing clearing, ProjectRepository projects) {
        this.clearing = clearing;
        this.projects = projects;
    }

    @Override
    public void cardChanged(CardChange change) {
        if ("card.moved".equals(change.type()) && change.cardId() != null) {
            projects.findById(change.projectId()).ifPresent(project -> clearing.afterMove(project, change.cardId()));
        }
    }
}
