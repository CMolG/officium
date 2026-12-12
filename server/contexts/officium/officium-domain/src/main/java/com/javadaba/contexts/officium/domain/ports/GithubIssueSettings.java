package com.javadaba.contexts.officium.domain.ports;

/** Per-repository switch of the GitHub issue intake (JAVA-2158): off by default. */
public interface GithubIssueSettings {

    String DEFAULT_LABEL = "officium";

    Settings find(String repo);

    void save(String repo, boolean enabled, String label);

    /** What the last {@code installation} event said about Issues access; empty when none was seen since. */
    java.util.Optional<Permission> issuesPermission(long installationId);

    void saveIssuesPermission(long installationId, boolean granted, String approvalUrl);

    /** {@code approvalUrl} is where the installation's owner approves the Issues permission. */
    record Permission(boolean granted, String approvalUrl) {
    }

    record Settings(boolean enabled, String label) {

        public static Settings off() {
            return new Settings(false, DEFAULT_LABEL);
        }
    }
}
