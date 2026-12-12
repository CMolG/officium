package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.DocExportService;
import io.micrometer.core.instrument.MeterRegistry;
import io.smallrye.common.annotation.Blocking;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import org.jboss.logging.Logger;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * {@code GET /officium/v1/projects/{projectId}/docs/{collection}:export} (JAVA-811, contract §8.7): a collection
 * as a Markdown zip, streamed. Its own class so {@link OfficiumDocResource} stays under its size limit. Every
 * check runs in {@code prepare}, before the first byte, so a failure is a plain HTTP error; once streaming has
 * started a failure aborts the connection and the zip is never finished, so it never reads as complete.
 */
@Path("/officium/v1/projects/{projectId}/docs/{collection: .+}:export")
public class OfficiumDocExportResource {

    private static final Logger LOG = Logger.getLogger(OfficiumDocExportResource.class);

    private final DocExportService exports;
    private final AccountSessionCodec codec;
    private final MeterRegistry meters;

    public OfficiumDocExportResource(DocExportService exports, AccountSessionCodec codec, MeterRegistry meters) {
        this.exports = exports;
        this.codec = codec;
        this.meters = meters;
    }

    @GET
    @Blocking
    @Produces({MediaType.APPLICATION_JSON, "application/zip"})
    public Response export(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, @PathParam("collection") String collection) {
        UUID accountId = OfficiumSession.require(codec, session).accountId();
        DocExportService.Plan plan = exports.prepare(accountId, projectId, collection);
        String name = URLEncoder.encode(plan.fileName(), StandardCharsets.UTF_8).replace("+", "%20");
        StreamingOutput body = out -> {
            long started = System.nanoTime();
            try {
                DocExportService.Stats stats = plan.writeTo(out);
                meters.counter("officium_doc_export_total", "outcome", "ok").increment();
                meters.counter("officium_doc_export_bytes_total").increment(stats.bytes());
                LOG.infof("doc export project=%s collection=%s pages=%d files=%d bytes=%d ms=%d", projectId,
                        plan.collection(), stats.pages(), stats.files(), stats.bytes(),
                        (System.nanoTime() - started) / 1_000_000);
            } catch (java.io.IOException | RuntimeException failure) {
                meters.counter("officium_doc_export_total", "outcome", "failed").increment();
                LOG.warnf(failure, "doc export failed project=%s collection=%s", projectId, plan.collection());
                throw failure;
            }
        };
        return Response.ok(body).type("application/zip")
                .header("Content-Disposition", "attachment; filename=\"" + asciiName(plan.fileName())
                        + "\"; filename*=UTF-8''" + name)
                .header("Cache-Control", "private, no-store").build();
    }

    private static String asciiName(String fileName) {
        return fileName.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
