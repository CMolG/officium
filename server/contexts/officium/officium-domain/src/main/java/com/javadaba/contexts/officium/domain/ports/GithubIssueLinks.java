package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.github.GithubIssueLink;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The issue-to-card links of the GitHub intake lane (JAVA-2158), and its outbox by comparison. */
public interface GithubIssueLinks {

    /** {@code false} when the issue already has a link: one issue, one card. */
    boolean create(GithubIssueLink link);

    Optional<GithubIssueLink> byIssue(long issueId);

    Optional<GithubIssueLink> byCard(UUID cardId);

    int createdSince(String repo, Instant since);

    void want(UUID cardId, String state);

    /** Links whose wanted state GitHub was not told yet, oldest first. */
    List<GithubIssueLink> due(int limit);

    /** Links whose issue is still open on GitHub (not completed, not rejected), up to {@code limit}. */
    List<GithubIssueLink> open(int limit);

    void posted(long issueId, String state);
}
