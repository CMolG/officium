package com.javadaba.contexts.officium.application.github;

import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.application.ProjectAccessGuard;
import com.javadaba.contexts.officium.domain.Role;
import com.javadaba.contexts.officium.domain.github.GithubRepository;
import com.javadaba.contexts.officium.domain.ports.GithubIssueGateway;
import com.javadaba.contexts.officium.domain.ports.GithubIssueSettings;
import com.javadaba.contexts.officium.domain.ports.GithubRepositoryRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/** The owner's switch for the GitHub issues lane of one connected repository (JAVA-2158); off until set. */
@ApplicationScoped
public class GithubIssueIntakeSettings {

    private final ProjectAccessGuard guard;
    private final GithubRepositoryRepository repositories;
    private final GithubIssueSettings settings;
    private final GithubIssueGateway gateway;

    @Inject
    public GithubIssueIntakeSettings(ProjectAccessGuard guard, GithubRepositoryRepository repositories,
            GithubIssueSettings settings, GithubIssueGateway gateway) {
        this.guard = guard;
        this.repositories = repositories;
        this.settings = settings;
        this.gateway = gateway;
    }

    /** The switch plus what the installation granted: {@code granted}, {@code missing} or {@code unknown}. */
    public record View(boolean enabled, String label, String issuesPermission, String approvalUrl) {
    }

    private View view(GithubRepository repository, GithubIssueSettings.Settings saved) {
        var permission = settings.issuesPermission(repository.installationId());
        String state = permission.map(p -> p.granted() ? "granted" : "missing").orElse("unknown");
        return new View(saved.enabled(), saved.label(), state,
                permission.filter(p -> !p.granted()).map(GithubIssueSettings.Permission::approvalUrl).orElse(null));
    }

    /** The switch of a repository this project feeds; any member of the project reads it. */
    public View get(UUID accountId, UUID projectId, String repo) {
        guard.requireAccess(projectId, accountId);
        String name = GithubEvents.normalizeRepo(repo);
        return view(connected(projectId, name), settings.find(name));
    }

    private GithubRepository connected(UUID projectId, String name) {
        return repositories.find(name).filter(found -> projectId.equals(found.projectId()))
                .orElseThrow(() -> OfficiumException.notFound("github_repository_not_connected",
                        "\"" + name + "\" does not feed this project"));
    }

    /** The saved switch of a repository this project feeds; a blank label keeps the default. */
    public View set(UUID accountId, UUID projectId, String repo, boolean enabled,
            String label) {
        if (guard.requireAccess(projectId, accountId).role() != Role.OWNER) {
            throw OfficiumException.forbidden("owner_only", "Only the project's owner turns the GitHub intake on");
        }
        String name = GithubEvents.normalizeRepo(repo);
        GithubRepository repository = connected(projectId, name);
        if (enabled && !gateway.configured()) {
            throw new OfficiumException("github_app_key_missing",
                    "The GitHub App id or private key is not configured, so the issues lane cannot be turned on", 412);
        }
        if (enabled && settings.issuesPermission(repository.installationId()).filter(p -> !p.granted()).isPresent()) {
            throw new OfficiumException("github_issues_permission_missing",
                    "The GitHub App installation has no Issues write permission yet: approve it at "
                            + settings.issuesPermission(repository.installationId()).get().approvalUrl(),
                    412);
        }
        String chosen = label == null || label.isBlank() ? GithubIssueSettings.DEFAULT_LABEL : label.strip();
        settings.save(name, enabled, chosen);
        return view(repository, new GithubIssueSettings.Settings(enabled, chosen));
    }
}
