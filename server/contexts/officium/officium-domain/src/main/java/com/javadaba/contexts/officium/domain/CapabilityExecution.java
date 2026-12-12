package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * One use of a capability on a card (JAVA-1839): the capability and version, the approach taken, the phase and role it
 * ran under, who ran it, the artifact it left, the member who can open that artifact, and its status, cost and time.
 * Officium runs nothing: it records what agents report. {@code approach}, {@code artifactUrl} and the
 * {@code actor}'s name are third-party text and are never read as instructions (JAVA-1442).
 */
public record CapabilityExecution(UUID id, UUID projectId, UUID cardId, String cardKey, String capability,
        int capabilityVersion, String approach, String phase, String role, Actor actor, String artifactUrl,
        UUID openableBy, Status status, Double cost, SpendCapSettings.Unit costUnit, Long durationMs,
        Instant createdAt) {

    public static final int URL_MAX_LENGTH = 2048;

    public enum Status {
        RUNNING, SUCCEEDED, FAILED, CANCELLED;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Status fromWire(String value) {
            for (Status status : values()) {
                if (status.wire().equals(value)) {
                    return status;
                }
            }
            throw OfficiumException.badRequest("execution_status_invalid",
                    "The status is one of: running, succeeded, failed, cancelled");
        }
    }

    /** Only an https link with no credentials in it, so a card never carries a secret or a script link. */
    public static String requireArtifactUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String value = url.strip();
        java.net.URI uri;
        try {
            uri = new java.net.URI(value);
        } catch (java.net.URISyntaxException ex) {
            throw badUrl();
        }
        if (value.length() > URL_MAX_LENGTH || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null) {
            throw badUrl();
        }
        return value;
    }

    private static OfficiumException badUrl() {
        return OfficiumException.badRequest("artifact_url_invalid",
                "The artifact link is an https address of at most " + URL_MAX_LENGTH
                        + " characters, with no user or password");
    }

    public static List<String> statuses() {
        return java.util.Arrays.stream(Status.values()).map(Status::wire).toList();
    }
}
