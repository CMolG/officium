package com.javadaba.contexts.officium.application.mcp;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.javadaba.contexts.officium.application.CardContractEvaluator;
import com.javadaba.contexts.officium.application.CardContractView;
import com.javadaba.contexts.officium.application.CardDetailView;
import com.javadaba.contexts.officium.application.WorkPick;
import com.javadaba.contexts.officium.application.mcp.OfficiumMcpRegistry.OfficiumCaller;
import com.javadaba.platform.mcp.McpOperation;

import java.util.List;
import java.util.Set;

/**
 * card://JAVA-2602: the card reads an agent plans from answer the card's {@code contract} beside it (the version a
 * write sends, each status it could move to with what stands in the way, the caller's preconditions), so a move is
 * planned from what the board will check instead of learned from its refusal. Only on the MCP: REST and the board keep
 * their shapes. The table's operations are decorated here because the registry is at its size allowance.
 */
final class McpCardContracts {

    private static final Set<String> READS = Set.of("cards.get", "cards.next", "cards.unit");
    private static final String NOTE = " The answer also carries `contract` {projectId, expectedVersion (the "
            + "version a write sends), transitions [{to, allowed, unmet [{code, message}], requires [params]}], "
            + "preconditions {met, unmet}}: the board's own move contracts, checked for you without writing "
            + "(not with `view: \"full\"`, which answers what REST answers).";

    private McpCardContracts() {
    }

    /** A card detail with its contract, flattened as the detail alone was. */
    record DetailAnswer(@JsonUnwrapped CardDetailView detail, CardContractView contract) {
    }

    /** A unit of work with the contract of the card it answers, flattened as the unit alone was. */
    record PickAnswer(@JsonUnwrapped WorkPick pick, CardContractView contract) {
    }

    static List<McpOperation<OfficiumCaller>> decorate(List<McpOperation<OfficiumCaller>> operations,
            CardContractEvaluator contracts) {
        if (contracts == null) {
            return operations;
        }
        return operations.stream().map(op -> READS.contains(op.key()) ? withContract(op, contracts) : op).toList();
    }

    private static McpOperation<OfficiumCaller> withContract(McpOperation<OfficiumCaller> op,
            CardContractEvaluator contracts) {
        // `view: "full"` answers what REST answers, byte for byte (the parity OfficiumMcpResourceTest pins), so the
        // contract rides on the agent-shaped views only.
        return new McpOperation<>(op.key(), op.summary() + NOTE, op.mode(), op.scope(), op.inputSchema(),
                op.example(), (caller, params) -> "full".equals(params.path("view").asText(null))
                        ? op.handler().handle(caller, params)
                        : answer(op.handler().handle(caller, params), caller, contracts));
    }

    static Object answer(Object read, OfficiumCaller caller, CardContractEvaluator contracts) {
        return switch (read) {
            case CardDetailView detail -> new DetailAnswer(detail,
                    contracts.of(caller.accountId(), detail.card(), caller.actor()));
            case WorkPick pick -> new PickAnswer(pick, contracts.of(caller.accountId(), pick.card(), caller.actor()));
            case null -> null;
            default -> read;
        };
    }
}
