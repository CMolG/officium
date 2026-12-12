package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ThirdPartyText;
import com.javadaba.contexts.officium.domain.github.GithubIssueLink;
import com.javadaba.contexts.officium.domain.github.GithubRepository;
import com.javadaba.contexts.officium.domain.github.IssueStates;
import com.javadaba.contexts.officium.domain.ports.GithubIssueLinks;
import com.javadaba.contexts.officium.domain.ports.GithubIssueSettings;
import com.javadaba.contexts.officium.domain.ports.GithubRepositoryRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

/**
 * The GitHub issues intake lane (JAVA-2158): an issue carrying the repository's intake label becomes a
 * card in Refine, and a person closing it rejects that card while nobody has shipped work for it. Off
 * by default per repository; the issue's words reach the card only as a quote ({@link ThirdPartyText}).
 */
@ApplicationScoped
public class GithubIssueIntake {

    private static final Logger LOG = Logger.getLogger(GithubIssueIntake.class.getName());

    /** A repository can open this many cards a day: a flood of labeled issues is a flood of cards. */
    static final int DAILY_CAP = 50;

    private static final Set<Status> SETTLED = Set.of(Status.REVIEW, Status.DEPLOY, Status.DONE, Status.REJECTED);

    private final GithubIssueSettings settings;
    private final GithubIssueLinks links;
    private final GithubRepositoryRepository repositories;
    private final IssueCardDesk desk;
    private final Clock clock;

    @Inject
    public GithubIssueIntake(GithubIssueSettings settings, GithubIssueLinks links,
            GithubRepositoryRepository repositories, IssueCardDesk desk) {
        this(settings, links, repositories, desk, Clock.systemUTC());
    }

    GithubIssueIntake(GithubIssueSettings settings, GithubIssueLinks links, GithubRepositoryRepository repositories,
            IssueCardDesk desk, Clock clock) {
        this.settings = settings;
        this.links = links;
        this.repositories = repositories;
        this.desk = desk;
        this.clock = clock;
    }

    /** A verified `issues` delivery as the webhook answers it: the card it opened or rejected, or why it was ignored. */
    public GithubService.Outcome deliver(com.fasterxml.jackson.databind.JsonNode payload) {
        Result result = handle(GithubIssueEvents.issue(payload));
        return result.ignored() != null
                ? GithubService.Outcome.ignored("issues", result.ignored())
                : new GithubService.Outcome("issues", false, null, java.util.List.of(result.cardKey()),
                        java.util.List.of());
    }

    /** What one issue event did: the card key it opened or rejected, or why it was ignored. */
    public record Result(String ignored, String cardKey) {

        static Result ignored(String reason) {
            return new Result(reason, null);
        }
    }

    public Result handle(GithubIssueEvents.Issue issue) {
        if (issue.senderIsBot()) {
            return Result.ignored("bot_sender");
        }
        Optional<GithubRepository> repository = repositories.find(issue.repo()).filter(r -> r.projectId() != null);
        if (repository.isEmpty()) {
            return Result.ignored("repository_not_connected");
        }
        GithubIssueSettings.Settings intake = settings.find(issue.repo());
        if (!intake.enabled()) {
            return Result.ignored("intake_off");
        }
        return switch (issue.action()) {
            case "labeled" -> intake.label().equalsIgnoreCase(issue.label())
                    ? open(issue, repository.get())
                    : Result.ignored("other_label");
            case "opened" -> issue.labels().contains(intake.label().toLowerCase(Locale.ROOT))
                    ? open(issue, repository.get())
                    : Result.ignored("no_intake_label");
            case "closed" -> closedByPerson(issue, repository.get());
            default -> Result.ignored("unhandled_action");
        };
    }

    private Result open(GithubIssueEvents.Issue issue, GithubRepository repository) {
        if (links.byIssue(issue.id()).isPresent()) {
            return Result.ignored("already_taken_in");
        }
        Instant now = Instant.now(clock);
        if (links.createdSince(issue.repo(), now.minus(Duration.ofDays(1))) >= DAILY_CAP) {
            LOG.warning("GitHub intake cap reached for " + issue.repo());
            return Result.ignored("daily_cap");
        }
        String title = "[GitHub] " + ThirdPartyText.singleLine(issue.title(), 80);
        String description = ThirdPartyText.quote("a GitHub issue", issue.body())
                + "\n\n| | |\n| --- | --- |\n| Issue | " + issue.url() + " |\n| Reporter | "
                + ThirdPartyText.singleLine(issue.author(), 80) + " |\n";
        IssueCardDesk.Opened card = desk.open(repository.projectId(), title, description,
                "github-issue:" + issue.id(), issue.labels().contains("bug"));
        boolean linked = links.create(new GithubIssueLink(issue.id(), issue.repo(), repository.installationId(),
                issue.number(), repository.projectId(), card.cardId(), card.key(), IssueStates.QUEUED, null, now));
        return linked ? new Result(null, card.key()) : Result.ignored("already_taken_in");
    }

    private Result closedByPerson(GithubIssueEvents.Issue issue, GithubRepository repository) {
        Optional<GithubIssueLink> link = links.byIssue(issue.id());
        if (link.isEmpty()) {
            return Result.ignored("no_card");
        }
        Optional<Status> status = desk.statusOf(repository.projectId(), link.get().cardId());
        if (status.isEmpty() || SETTLED.contains(status.get())) {
            return Result.ignored("card_settled");
        }
        desk.rejectNotNeeded(repository.projectId(), link.get().cardId(),
                "The reporter closed the GitHub issue before the work shipped.");
        return new Result(null, link.get().cardKey());
    }
}
