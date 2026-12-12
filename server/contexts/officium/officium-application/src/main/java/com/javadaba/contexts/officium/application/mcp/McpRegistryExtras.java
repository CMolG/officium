package com.javadaba.contexts.officium.application.mcp;

import com.javadaba.contexts.officium.application.DocGraphService;
import com.javadaba.contexts.officium.application.DocPublicLinkService;
import com.javadaba.contexts.officium.application.github.GithubIssueIntakeSettings;
import com.javadaba.contexts.officium.application.HoldoutCheckService;
import com.javadaba.contexts.officium.application.ProtectedPathsService;
import com.javadaba.contexts.officium.application.SpendCapAdminService;
import com.javadaba.contexts.officium.application.SpendCapAnswerService;
import com.javadaba.contexts.officium.application.SystemaService;
import com.javadaba.contexts.officium.application.TelemetrySettingsService;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;

import java.util.ArrayList;
import java.util.List;

/** The operations {@link OfficiumMcpRegistry} appends after its main table, one group per service. */
final class McpRegistryExtras {

    private McpRegistryExtras() {
    }

    static List<McpOperation<OfficiumCaller>> operations(HoldoutCheckService holdoutChecks,
            SpendCapAdminService spendCaps, SpendCapAnswerService spendCapAnswers,
            GithubIssueIntakeSettings issueIntake,
            ProtectedPathsService protectedPaths, TelemetrySettingsService telemetry, DocGraphService docGraph,
            DocPublicLinkService links, SystemaService systema,
            com.javadaba.contexts.officium.application.MatrixOptionService matrixOptions,
            HomeReads homeMetrics,
            SharingReads sharing,
            CapabilityOperations capabilities,
            com.javadaba.contexts.officium.application.CardAttachmentService cardFiles) {
        List<McpOperation<OfficiumCaller>> operations = new ArrayList<>();
        operations.addAll(McpHoldoutChecks.operations(holdoutChecks));
        operations.addAll(McpSpendCaps.operations(spendCaps, spendCapAnswers));
        operations.addAll(McpGithub.issueOperations(issueIntake));
        operations.addAll(McpProtectedPaths.operations(protectedPaths));
        operations.addAll(McpTelemetry.operations(telemetry));
        operations.addAll(McpDocGraph.operations(docGraph, links));
        operations.addAll(McpSystema.operations(systema));
        operations.addAll(McpSystemaSweeps.operations(systema));
        operations.addAll(McpMatrixOptions.operations(matrixOptions));
        operations.addAll(McpHome.operations(homeMetrics.metrics()));
        operations.addAll(McpAway.operations(homeMetrics.away()));
        operations.addAll(McpSharing.operations(sharing.settings()));
        operations.addAll(McpWorking.operations(sharing.work()));
        operations.addAll(capabilities.operations());
        operations.addAll(McpCardAttachments.operations(cardFiles));
        return operations;
    }
}
