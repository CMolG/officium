package com.javadaba.contexts.officium.application.github;

import com.fasterxml.jackson.databind.JsonNode;
import com.javadaba.contexts.officium.domain.ports.GithubIssueSettings;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Set;

/** Remembers what each App installation granted for Issues, from its {@code installation} events (JAVA-2158). */
@ApplicationScoped
public class GithubIssuePermissions {

    private static final Set<String> REPORTING = Set.of("created", "new_permissions_accepted");

    private final GithubIssueSettings settings;

    @Inject
    public GithubIssuePermissions(GithubIssueSettings settings) {
        this.settings = settings;
    }

    /** Stores {@code permissions.issues} of a created or permission-approved installation; other events say nothing. */
    public void record(JsonNode payload) {
        if (!REPORTING.contains(payload.path("action").asText(""))) {
            return;
        }
        JsonNode installation = payload.path("installation");
        long id = installation.path("id").asLong();
        String login = installation.path("account").path("login").asText("");
        boolean organization = "Organization".equals(installation.path("account").path("type").asText(""));
        String url = organization
                ? "https://github.com/organizations/" + login + "/settings/installations/" + id
                : "https://github.com/settings/installations/" + id;
        settings.saveIssuesPermission(id, "write".equals(installation.path("permissions").path("issues").asText("")),
                url);
    }
}
