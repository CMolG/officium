package com.javadaba.apps.api.officium;

import jakarta.annotation.Priority;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.ext.Provider;

import java.util.Set;

/**
 * JAVA-411: an Officium JSON write with no body is read as {@code {}}. Quarkus REST hands a resource
 * {@code null} for an empty body (and answers 415 when there is no Content-Type at all), so every
 * endpoint would have to guard it by hand; one rule at the edge answers all of them the way
 * {@code {}} is answered. A pre-matching filter runs on the event loop, where the body cannot be read, so the
 * stream is wrapped and decides on its first read: empty, whitespace-only or a bare {@code null} is
 * {@code {}} whatever the framing (Content-Length, chunked, or none under HTTP/2).
 * The raw-body and non-JSON endpoints (doc files, presence beacon, GitHub webhook and stub) are
 * left untouched.
 */
@Provider
@PreMatching
@Priority(1000)
public class OfficiumEmptyBody implements ContainerRequestFilter {

    private static final String PREFIX = "officium/v1/";
    private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH");
    private static final Set<String> NOT_JSON = Set.of("/_files", "/presence", "/github/webhook", "/github/dev-stub");

    @Override
    public void filter(ContainerRequestContext ctx) {
        String path = ctx.getUriInfo().getPath();
        if (WRITES.contains(ctx.getMethod()) && path.contains(PREFIX) && NOT_JSON.stream().noneMatch(path::contains)) {
            if (ctx.getHeaderString(HttpHeaders.CONTENT_TYPE) == null || declaredEmpty(ctx)) {
                ctx.getHeaders().putSingle(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON);
            }
            ctx.setEntityStream(new OfficiumJsonBody(ctx.getEntityStream()));
        }
    }

    private static boolean declaredEmpty(ContainerRequestContext ctx) {
        String length = ctx.getHeaderString(HttpHeaders.CONTENT_LENGTH);
        return ctx.getHeaderString("Transfer-Encoding") == null && length != null && length.trim().equals("0");
    }
}
