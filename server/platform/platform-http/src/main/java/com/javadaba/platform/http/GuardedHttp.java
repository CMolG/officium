package com.javadaba.platform.http;

import com.javadaba.platform.http.BlockedTargetException.Reason;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * Sends a request only after {@link PublicUrlGuard} cleared its URL, and owns redirects so no hop
 * escapes the check: the underlying client never follows one by itself.
 *
 * <p>With {@code followRedirects} off, a 3xx comes back as an ordinary response (a failed delivery
 * for a webhook). With it on, the {@code Location} of a 301/302/303/307/308 answer to a GET is
 * resolved against the current URI (relative, absolute and scheme-relative alike), run through the
 * guard again, and followed up to {@value #MAX_HOPS} times; each intermediate body is closed. A
 * redirect from https to http is not followed (the JDK's own policy): the 3xx is returned, which
 * callers read as "not direct". A loop or a malformed {@code Location} is a
 * {@link BlockedTargetException}.
 */
public final class GuardedHttp {

    static final int MAX_HOPS = 5;
    private static final Set<Integer> REDIRECTS = Set.of(301, 302, 303, 307, 308);

    private final PublicUrlGuard guard;
    private final boolean followRedirects;
    private final HttpClient client;

    public GuardedHttp(PublicUrlGuard guard, Duration connectTimeout, boolean followRedirects) {
        this.guard = guard;
        this.followRedirects = followRedirects;
        this.client = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {
        URI current = guard.check(request.uri());
        HttpRequest hop = request;
        for (int hops = 0;; hops++) {
            HttpResponse<T> response = client.send(hop, handler);
            Optional<URI> next = followable(request, response, current);
            if (next.isEmpty()) {
                return response;
            }
            if (hops >= MAX_HOPS) {
                throw new BlockedTargetException(Reason.TOO_MANY_REDIRECTS, current.getHost());
            }
            close(response.body());
            current = guard.check(next.get());
            hop = HttpRequest.newBuilder(request, (name, value) -> true).uri(current).build();
        }
    }

    private Optional<URI> followable(HttpRequest request, HttpResponse<?> response, URI current)
            throws BlockedTargetException {
        if (!followRedirects || !REDIRECTS.contains(response.statusCode()) || !"GET".equals(request.method())) {
            return Optional.empty();
        }
        Optional<String> location = response.headers().firstValue("Location");
        if (location.isEmpty()) {
            return Optional.empty();
        }
        URI target;
        try {
            target = current.resolve(new URI(location.get().trim()));
        } catch (java.net.URISyntaxException | IllegalArgumentException ex) {
            throw new BlockedTargetException(Reason.BAD_REDIRECT, current.getHost());
        }
        boolean downgrade = "https".equalsIgnoreCase(current.getScheme())
                && "http".equalsIgnoreCase(target.getScheme());
        return downgrade ? Optional.empty() : Optional.of(target);
    }

    private static void close(Object body) {
        if (body instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // The next hop's outcome is what the caller sees.
            }
        }
    }
}
