package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.javadaba.contexts.officium.application.WritingService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.DocLint.Finding;
import com.javadaba.platform.mcp.McpOperation;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The writing checker's warnings on card writes (JAVA-1830). When the project turned the checker on, a card write
 * answers what it answered before plus {@code writing: [{field, rule, line, message}]}; with it off the answer is
 * the exact object it was. Nothing is refused.
 */
final class McpWritingNotes {

    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final String SENTENCE = " When the project's writing checker is on, the answer also has `writing`: "
            + "warnings (field, rule, line, message) on the text you wrote. Nothing is refused.";
    /** The text fields each operation writes. */
    private static final Map<String, List<String>> FIELDS = Map.of(
            "cards.create", List.of("description", "actionPlan"),
            "cards.update", List.of("description", "actionPlan"),
            "cards.comment", List.of("text"),
            "cards.requestHuman", List.of("why", "steps", "doneWhen"));

    private McpWritingNotes() {
    }

    static List<McpOperation<OfficiumCaller>> noted(List<McpOperation<OfficiumCaller>> operations,
            WritingService writing) {
        return operations.stream().map(op -> FIELDS.containsKey(op.key()) ? noted(op, writing) : op).toList();
    }

    private static McpOperation<OfficiumCaller> noted(McpOperation<OfficiumCaller> op, WritingService writing) {
        return new McpOperation<>(op.key(), op.summary() + SENTENCE, op.mode(), op.scope(), op.inputSchema(),
                op.example(), (caller, params) -> {
                    Object answer = op.handler().handle(caller, params);
                    ArrayNode notes = notes(op.key(), params, writing);
                    if (notes.isEmpty() || answer == null || answer instanceof List<?>) {
                        return answer;
                    }
                    ObjectNode out = answer instanceof ObjectNode node ? node.deepCopy() : MAPPER.valueToTree(answer);
                    out.set("writing", notes);
                    return out;
                });
    }

    private static ArrayNode notes(String key, JsonNode params, WritingService writing) {
        ArrayNode notes = MAPPER.createArrayNode();
        String project = params.path("projectId").asText("");
        if (project.isEmpty() || writing == null) {
            return notes;
        }
        UUID projectId = UUID.fromString(project);
        for (String field : FIELDS.get(key)) {
            for (Finding finding : writing.findings(projectId, params.path(field).asText(""))) {
                notes.add(MAPPER.createObjectNode().put("field", field).put("rule", finding.rule())
                        .put("line", finding.line()).put("message", finding.message()));
            }
        }
        return notes;
    }
}
