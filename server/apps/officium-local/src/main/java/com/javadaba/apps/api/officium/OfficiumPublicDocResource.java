package com.javadaba.apps.api.officium;

import com.javadaba.contexts.officium.application.DocPublicLinkService;
import com.javadaba.contexts.officium.application.PublicDocView;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Optional;
import java.util.Set;

/**
 * {@code /officium/v1/public/docs/{token}} (JAVA-807, contract §8.7): a page opened by its public link, with
 * no session. A token that never existed, was turned off or whose page is gone all answer the same 404. Every
 * answer carries no-index, no-referrer and no-store, and the token is never written to a log.
 */
@Path("/officium/v1/public/docs/{token}")
public class OfficiumPublicDocResource {

    private static final Set<String> INLINE = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private final DocPublicLinkService links;
    private final MeterRegistry meters;

    public OfficiumPublicDocResource(DocPublicLinkService links, MeterRegistry meters) {
        this.links = links;
        this.meters = meters;
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response page(@PathParam("token") String token) {
        Optional<PublicDocView> view = links.read(token);
        count(view.isPresent());
        return guarded(view.isPresent() ? Response.ok(view.get()) : Response.status(Response.Status.NOT_FOUND));
    }

    @GET
    @Path("/files/{name}")
    public Response file(@PathParam("token") String token, @PathParam("name") String name) {
        Optional<DocPublicLinkService.PublicFile> file = links.file(token, name);
        count(file.isPresent());
        if (file.isEmpty()) {
            return guarded(Response.status(Response.Status.NOT_FOUND));
        }
        String disposition = INLINE.contains(file.get().contentType()) ? "inline" : "attachment";
        return guarded(Response.ok(file.get().data(), file.get().contentType())
                .header("Content-Security-Policy", "default-src 'none'; sandbox; frame-ancestors 'none'")
                .header("Content-Disposition",
                        disposition + "; filename=\"" + name.replaceAll("[^A-Za-z0-9._-]", "_") + "\""));
    }

    private void count(boolean ok) {
        meters.counter("officium_doc_public_reads_total", "outcome", ok ? "ok" : "not_found").increment();
    }

    private static Response guarded(Response.ResponseBuilder answer) {
        return answer.header("X-Robots-Tag", "noindex, nofollow").header("Referrer-Policy", "no-referrer")
                .header("X-Content-Type-Options", "nosniff").header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }
}
