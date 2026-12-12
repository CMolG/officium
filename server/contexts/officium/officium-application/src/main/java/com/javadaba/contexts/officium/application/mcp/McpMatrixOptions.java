package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.MatrixOptionService;
import com.javadaba.contexts.officium.application.MatrixOptionViews.FitView;
import com.javadaba.contexts.officium.application.MatrixOptionViews.ImportView;
import com.javadaba.contexts.officium.application.MatrixOptionViews.OptionView;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.contexts.officium.domain.MatrixOptionKind;
import com.javadaba.contexts.officium.domain.Phase;
import com.javadaba.platform.mcp.McpOperation;
import com.javadaba.platform.mcp.McpParams;
import com.javadaba.platform.mcp.McpSchemas;

import java.util.List;
import java.util.Map;

/**
 * The three operations that import a market item into a project's matrix as an option for a phase (card://JAVA-1925):
 * the REST twins of {@code OfficiumMatrixOptionResource}.
 */
final class McpMatrixOptions {

    private static final String EX_PROJECT = "11111111-1111-1111-1111-111111111111";
    private static final String KINDS = "`kind` is role, mod or step";

    private McpMatrixOptions() {
    }

    static List<McpOperation<OfficiumCaller>> operations(MatrixOptionService options) {
        return List.of(
                new McpOperation<>("projects.matrixOptions",
                        "The market items this project imported as options for a phase of its role matrix: "
                                + "{kind, key, version, phase, importedBy, importedAt}. An option never changes a "
                                + "cell by itself.",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string()), List.of("projectId")),
                        Map.of("projectId", EX_PROJECT),
                        (caller, params) -> options.list(caller.accountId(), McpParams.uuid(params, "projectId"))
                                .stream()
                                .map(OptionView::of).toList()),
                new McpOperation<>("projects.matrixOptionFit",
                        "Each phase with whether a market item fits it and why: [{phase, fits, why}]. The same "
                                + "answer projects.importMatrixOption applies. " + KINDS + ".",
                        McpOperation.READ, "officium:read",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "kind", McpSchemas.string(),
                                "key", McpSchemas.string()), List.of("projectId", "kind", "key")),
                        Map.of("projectId", EX_PROJECT, "kind", "role", "key", "code-reviewer"),
                        (caller, params) -> options.fit(caller.accountId(), McpParams.uuid(params, "projectId"),
                                MatrixOptionKind.fromWire(McpParams.requiredString(params, "kind")),
                                McpParams.requiredString(params, "key")).stream().map(FitView::of).toList()),
                new McpOperation<>("projects.importMatrixOption",
                        "(Owner only) Imports a market item as an option for one phase of the project's matrix. "
                                + KINDS + ". Answers {status: imported|already, option}; 422 not_a_match when the "
                                + "item does not fit the phase, 409 newer_present (with `current`) when the project "
                                + "holds a newer version unless `replace` is true.",
                        McpOperation.WRITE, "officium:write",
                        McpSchemas.schema(Map.of("projectId", McpSchemas.string(), "kind", McpSchemas.string(),
                                "key", McpSchemas.string(), "phase", McpSchemas.string(), "replace",
                                McpSchemas.bool()), List.of("projectId", "kind", "key", "phase")),
                        Map.of("projectId", EX_PROJECT, "kind", "role", "key", "code-reviewer", "phase", "review"),
                        (caller, params) -> ImportView.of(options.importOption(caller.accountId(),
                                McpParams.uuid(params, "projectId"),
                                MatrixOptionKind.fromWire(McpParams.requiredString(params, "kind")),
                                McpParams.requiredString(params, "key"),
                                Phase.fromWire(McpParams.requiredString(params, "phase")),
                                McpParams.bool(params, "replace", false), caller.actor()))));
    }
}
