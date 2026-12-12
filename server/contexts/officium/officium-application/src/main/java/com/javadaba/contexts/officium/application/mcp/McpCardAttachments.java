package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.AttachmentView;
import com.javadaba.contexts.officium.application.CardAttachmentService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.platform.mcp.McpImage;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A card's files over the MCP (JAVA-3090), the twin of {@code …/cards/{key}/attachments}. Bytes travel in as
 * base64, 5 MB decoded at most. An image comes back as an image content block, so the model sees it; any other
 * file comes back as {@code contentBase64}. {@code cards.get} lists a card's files under {@code attachments}.
 */
final class McpCardAttachments {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";
    private static final String EX_ATTACHMENT = "22222222-2222-2222-2222-222222222222";
    private static final Set<String> PICTURES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private McpCardAttachments() {
    }

    static List<McpOperation<OfficiumCaller>> operations(CardAttachmentService files) {
        Map<String, Object> fileProps = Map.of("projectId", McpSchemas.string(), "cardId", McpCardRef.schema(),
                "attachmentId", McpSchemas.string());
        Map<String, Object> fileExample = Map.of("projectId", EX_PROJECT, "cardId", "OFF-12", "attachmentId",
                EX_ATTACHMENT);
        return List.of(
                new McpOperation<>("cards.attach",
                        "Attaches a file to a card (editor+), 5 MB at most once decoded: give `name`, `contentType` "
                                + "and `contentBase64`. A screenshot is the usual one: attach what you built next to "
                                + "the design it follows. The server reduces a JPEG or PNG to the lightest file an AI "
                                + "can still read (1568 px on the long side at most, text and edges kept) and strips "
                                + "its EXIF, GPS and XMP. HEIC, AVIF, TIFF, animated PNG and SVG are refused. Answers "
                                + "the file's `id`, which `cards.attachment` reads.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "cardId", McpCardRef.schema(),
                                "name", McpSchemas.string(), "contentType", McpSchemas.string(), "contentBase64",
                                McpSchemas.string()),
                                List.of("projectId", "cardId", "name", "contentType", "contentBase64")),
                        Map.of("projectId", EX_PROJECT, "cardId", "OFF-12", "name", "built.png", "contentType",
                                "image/png", "contentBase64", "iVBORw0KGgo="),
                        (caller, params) -> AttachmentView.of(files.upload(caller.accountId(),
                                McpParams.uuid(params, "projectId"), McpParams.requiredString(params, "cardId"),
                                McpParams.requiredString(params, "name"),
                                McpParams.requiredString(params, "contentType"),
                                decode(McpParams.requiredString(params, "contentBase64")),
                                CardAttachmentService.MCP_MAX_BYTES, caller.actor()))),
                new McpOperation<>("cards.attachment",
                        "Reads one of a card's files by its `attachmentId` (from `cards.get`'s `attachments`). An "
                                + "image comes back as an image you can look at, with its fields as text; any other "
                                + "file as `contentBase64`. A file kept on a project's machine before attachments "
                                + "moved to Officium answers `attachment_on_machine`.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(fileProps, List.of("projectId", "cardId", "attachmentId")), fileExample,
                        (caller, params) -> {
                            var content = files.read(caller.accountId(), McpParams.uuid(params, "projectId"),
                                    McpParams.requiredString(params, "cardId"), McpParams.uuid(params, "attachmentId"));
                            Map<String, Object> fields = new LinkedHashMap<>();
                            fields.put("attachment", AttachmentView.of(content.attachment()));
                            String type = content.attachment().contentType();
                            if (PICTURES.contains(type)) {
                                return McpImage.of(fields, type, content.data());
                            }
                            fields.put("contentBase64", Base64.getEncoder().encodeToString(content.data()));
                            return fields;
                        }),
                new McpOperation<>("cards.detach",
                        "Deletes one of a card's files (editor+).",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(fileProps, List.of("projectId", "cardId", "attachmentId")), fileExample,
                        (caller, params) -> {
                            files.delete(caller.accountId(), McpParams.uuid(params, "projectId"),
                                    McpParams.requiredString(params, "cardId"), McpParams.uuid(params, "attachmentId"),
                                    caller.actor());
                            return Map.of("deleted", true);
                        }));
    }

    /** Refuses before decoding: base64 is 4 characters per 3 bytes. */
    private static byte[] decode(String base64) {
        if (base64.length() > CardAttachmentService.MCP_MAX_BYTES * 4 / 3 + 8) {
            throw new OfficiumException("attachment_too_large", "Over MCP a file is 5 MB at most", 413);
        }
        try {
            return Base64.getMimeDecoder().decode(base64);
        } catch (IllegalArgumentException ex) {
            throw OfficiumException.badRequest("invalid_base64", "`contentBase64` is not valid base64");
        }
    }
}
