package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.domain.github.GithubIssueLink;
import com.javadaba.contexts.officium.domain.github.IssueStates;
import com.javadaba.contexts.officium.domain.ports.GithubIssueGateway;
import com.javadaba.contexts.officium.domain.ports.GithubIssueLinks;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.logging.Logger;

/** Tells GitHub the state each linked issue now wants, once per state (JAVA-2158). A failure stays due and retries. */
@ApplicationScoped
public class GithubIssueDrain {

    private static final Logger LOG = Logger.getLogger(GithubIssueDrain.class.getName());
    private static final int BATCH = 20;

    private static final int OPEN = 200;

    private final GithubIssueLinks links;
    private final GithubIssueGateway gateway;
    private final IssueCardDesk desk;

    @Inject
    public GithubIssueDrain(GithubIssueLinks links, GithubIssueGateway gateway, IssueCardDesk desk) {
        this.links = links;
        this.gateway = gateway;
        this.desk = desk;
    }

    /**
     * A person's wall is another card, so no event of the linked card tells of it: each open link is read
     * again here and wants the state its card now implies.
     */
    private void refresh() {
        for (GithubIssueLink link : links.open(OPEN)) {
            desk.statusOf(link.projectId(), link.cardId())
                    .map(status -> IssueStates.of(status, desk.waitingOnPerson(link.projectId(), link.cardId())))
                    .filter(state -> !state.equals(link.wantedState()))
                    .ifPresent(state -> links.want(link.cardId(), state));
        }
    }

    /** @return how many issues were told */
    public int drain() {
        refresh();
        int told = 0;
        for (GithubIssueLink link : links.due(BATCH)) {
            String state = link.wantedState();
            try {
                gateway.sync(link, IssueStates.comment(state, link.cardKey()), IssueStates.labels(state),
                        IssueStates.closeReason(state));
                links.posted(link.issueId(), state);
                told++;
            } catch (GithubIssueGateway.GatewayException e) {
                LOG.warning("GitHub issue " + link.repo() + "#" + link.number() + " not updated: " + e.code());
            }
        }
        return told;
    }
}
