package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.application.CardChangeListener;
import com.javadaba.contexts.officium.domain.github.GithubIssueLink;
import com.javadaba.contexts.officium.domain.github.IssueStates;
import com.javadaba.contexts.officium.domain.ports.GithubIssueLinks;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;

/**
 * A card that came from a GitHub issue changes phase: the issue's wanted state follows (JAVA-2158). One
 * indexed read for any card; only a linked card writes, and the drain does the talking to GitHub.
 */
@ApplicationScoped
public class GithubIssueFollower implements CardChangeListener {

    private final GithubIssueLinks links;
    private final IssueCardDesk desk;

    @Inject
    public GithubIssueFollower(GithubIssueLinks links, IssueCardDesk desk) {
        this.links = links;
        this.desk = desk;
    }

    @Override
    public void cardChanged(CardChange change) {
        if (change.deleted()) {
            return;
        }
        Optional<GithubIssueLink> link = links.byCard(change.cardId());
        if (link.isEmpty()) {
            return;
        }
        desk.statusOf(change.projectId(), change.cardId())
                .map(status -> IssueStates.of(status, desk.waitingOnPerson(change.projectId(), change.cardId())))
                .filter(state -> !state.equals(link.get().wantedState()))
                .ifPresent(state -> links.want(change.cardId(), state));
    }
}
