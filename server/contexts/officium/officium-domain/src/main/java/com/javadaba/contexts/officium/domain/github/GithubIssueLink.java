package com.javadaba.contexts.officium.domain.github;

import java.time.Instant;
import java.util.UUID;

/**
 * A GitHub issue and the card it became (JAVA-2158). {@code wantedState} is what the card's phase says
 * the issue should show; {@code postedState} is what GitHub was last told. The two differing is the
 * outbox: the drain posts the wanted state once and records it.
 */
public record GithubIssueLink(long issueId, String repo, long installationId, int number, UUID projectId,
        UUID cardId, String cardKey, String wantedState, String postedState, Instant createdAt) {

    public boolean due() {
        return !wantedState.equals(postedState);
    }

    public GithubIssueLink wanting(String state) {
        return new GithubIssueLink(issueId, repo, installationId, number, projectId, cardId, cardKey, state,
                postedState, createdAt);
    }

    public GithubIssueLink posted(String state) {
        return new GithubIssueLink(issueId, repo, installationId, number, projectId, cardId, cardKey, wantedState,
                state, createdAt);
    }
}
