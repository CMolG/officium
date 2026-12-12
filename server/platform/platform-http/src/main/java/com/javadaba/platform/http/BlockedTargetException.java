package com.javadaba.platform.http;

import java.io.IOException;

/**
 * A URL the guard refuses to connect to. It is an {@link IOException} so every adapter's existing
 * "the fetch failed" path (a dead station, a failed delivery) already handles it; only the
 * tenant-facing paths map it to their own outcome.
 *
 * <p>The message carries the reason class and nothing else: never the resolved address or the
 * range, which would tell a tenant what exists inside the network. {@link #host()} is the host
 * only, never the path or query, because Slack and Discord keep their token in the path.
 */
public class BlockedTargetException extends IOException {

    public enum Reason {
        MALFORMED, SCHEME, HOST, UNRESOLVED, NON_PUBLIC, BAD_REDIRECT, TOO_MANY_REDIRECTS
    }

    private final Reason reason;
    private final String host;

    public BlockedTargetException(Reason reason, String host) {
        super("target not allowed: " + reason.name().toLowerCase(java.util.Locale.ROOT));
        this.reason = reason;
        this.host = host;
    }

    public Reason reason() {
        return reason;
    }

    /** The URL's host, or {@code null} when the URL did not parse far enough to have one. */
    public String host() {
        return host;
    }
}
