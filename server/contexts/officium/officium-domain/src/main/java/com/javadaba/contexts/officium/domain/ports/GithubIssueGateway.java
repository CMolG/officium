package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.github.GithubIssueLink;

import java.util.List;

/** What Officium tells GitHub about an issue it took in (JAVA-2158). */
public interface GithubIssueGateway {

    /**
     * Posts one comment, sets the issue's {@code officium:*} labels to exactly {@code labels}, and closes
     * it with {@code closeReason} ({@code completed} or {@code not_planned}) when that is not null.
     *
     * @throws GatewayException when GitHub did not take it; the drain tries again on its next tick
     */
    void sync(GithubIssueLink link, String comment, List<String> labels, String closeReason);

    /** {@code false} while the GitHub App id or private key is not configured: the lane cannot be turned on. */
    default boolean configured() {
        return true;
    }

    /** {@code code} is a stable reason such as {@code github_app_key_missing}. */
    final class GatewayException extends RuntimeException {

        private final String code;

        public GatewayException(String code, String detail) {
            super(code + ": " + detail);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }
}
