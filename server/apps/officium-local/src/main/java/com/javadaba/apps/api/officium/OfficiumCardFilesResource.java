package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.AttachmentView;
import com.javadaba.contexts.officium.application.CardAttachmentService;
import com.javadaba.contexts.officium.domain.CardAttachment;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * {@code /officium/v1/projects/{projectId}/cards/{keyOrId}/attachments} (JAVA-3090): a card's files, kept on our
 * server. The upload is the raw body, its type in {@code Content-Type} and its name in {@code ?name=}; an image is
 * reduced for AI reading before it is kept. Its own class because this template carries more literal text than the
 * card routes', so it wins for these URLs, and the card resource stays within its size.
 *
 * <p>A file is served under a locked-down policy whatever it is: the stored type, {@code nosniff} and a sandboxing
 * CSP, inline only for the four image types a card draws. An id's bytes never change, so the answer is immutable.
 */
@Path("/officium/v1/projects/{projectId}/cards/{keyOrId}/attachments")
public class OfficiumCardFilesResource {

    private static final Set<String> INLINE = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private final CardAttachmentService attachments;
    private final OfficiumFileSwitchboard switchboard;
    private final AccountSessionCodec codec;

    public OfficiumCardFilesResource(CardAttachmentService attachments, OfficiumFileSwitchboard switchboard,
            AccountSessionCodec codec) {
        this.attachments = attachments;
        this.switchboard = switchboard;
        this.codec = codec;
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<AttachmentView> list(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("keyOrId") String keyOrId) {
        AccountSession account = OfficiumSession.require(codec, session);
        return attachments.list(account.accountId(), projectId, keyOrId).stream().map(AttachmentView::of).toList();
    }

    @POST
    @Consumes(MediaType.WILDCARD)
    @Produces(MediaType.APPLICATION_JSON)
    public Response upload(@CookieParam(OfficiumSession.COOKIE) String session,
            @HeaderParam(HttpHeaders.CONTENT_TYPE) String contentType, @PathParam("projectId") UUID projectId,
            @PathParam("keyOrId") String keyOrId, @QueryParam("name") String name, byte[] body) {
        AccountSession account = OfficiumSession.require(codec, session);
        CardAttachment saved = attachments.upload(account.accountId(), projectId, keyOrId, name, contentType, body,
                CardAttachmentService.MAX_SIZE_BYTES, OfficiumSession.actorOf(account));
        return Response.status(Response.Status.CREATED).entity(AttachmentView.of(saved)).build();
    }

    @GET
    @Path("/{attachmentId}")
    // JSON first: an error answer has no type of its own, and negotiates to this list's head.
    @Produces({MediaType.APPLICATION_JSON, MediaType.WILDCARD})
    public Response read(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("keyOrId") String keyOrId,
            @PathParam("attachmentId") UUID attachmentId) {
        AccountSession account = OfficiumSession.require(codec, session);
        CardAttachmentService.Content content = attachments.read(account.accountId(), projectId, keyOrId,
                attachmentId);
        String type = content.attachment().contentType();
        String disposition = INLINE.contains(type) ? "inline" : "attachment";
        String encoded = URLEncoder.encode(content.attachment().name(), StandardCharsets.UTF_8).replace("+", "%20");
        return Response.ok(content.data(), type)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=31536000, immutable")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox; frame-ancestors 'none'")
                .header("Content-Disposition", disposition + "; filename*=UTF-8''" + encoded).build();
    }

    /** A machine-era file is also removed from the machine when it is online (JDB-242); a kept one is just gone. */
    @DELETE
    @Path("/{attachmentId}")
    public Response delete(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("keyOrId") String keyOrId,
            @PathParam("attachmentId") UUID attachmentId) {
        AccountSession account = OfficiumSession.require(codec, session);
        CardAttachment removed = attachments.delete(account.accountId(), projectId, keyOrId, attachmentId,
                OfficiumSession.actorOf(account));
        if (!removed.stored() && removed.path() != null) {
            switchboard.deleteOnMachine(projectId, removed.path());
        }
        return Response.noContent().build();
    }
}
