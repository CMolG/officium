package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.javadaba.contexts.officium.domain.EpicFixtures.blocks;
import static com.javadaba.contexts.officium.domain.EpicFixtures.child;
import static com.javadaba.contexts.officium.domain.EpicFixtures.epic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2612: the contract-owning checkpoint first, and a testable plan before an epic's card leaves Refine. */
class ContractFirstTest {

    private static final CardWorkflow WORKFLOW = new CardWorkflow(
            Map.of(Phase.REFINE, new CardWorkflow.Pick("tech-lead", List.of())), Map.of());
    private static final GoverningWorkflow FROM_EPIC = new GoverningWorkflow(WORKFLOW, "JAVA-1", true, "");
    private static final GoverningWorkflow OWN = new GoverningWorkflow(WORKFLOW, null, false, "");
    private static final String HEAD = "Base: feat/cb\nRole: tech-lead\n";
    private static final String TESTABLE = HEAD + """
            Contract: `Ledger.report(Report) -> Result`
            Conditions: a lower sequence never replaces a newer one
            Error modes: an impossible track is `invalid_params`
            Test specs: LedgerContract, two reports out of order
            Acceptance:
            - Does an older report landing late leave the newer one?
            """;

    private static List<String> keys(List<EpicCheckpoints.Checkpoint> checkpoints) {
        return checkpoints.stream().map(c -> c.card().key()).toList();
    }

    @Test
    void theContractOwnerIsBuiltFirstWhateverItsRankAndTheTestCardStaysLast() {
        Card e = epic("JAVA-1").card();
        Card ui = child("JAVA-2", "JAVA-1").rank(0).card();
        Card api = child("JAVA-3", "JAVA-1").rank(1).card();
        Card owner = child("JAVA-4", "JAVA-1").rank(9).tags(EpicCheckpoints.CONTRACT_TAG).card();
        Card test = child("JAVA-5", "JAVA-1").category(Category.TESTING).tags(EpicCheckpoints.TEST_TAG).card();

        assertThat(keys(EpicCheckpoints.of("JAVA-1", List.of(e, ui, api, owner, test), List.of())))
                .containsExactly("JAVA-4", "JAVA-2", "JAVA-3", "JAVA-5");
    }

    @Test
    void siblingBlocksStillHoldAfterTheContractOwner() {
        Card e = epic("JAVA-1").card();
        Card ui = child("JAVA-2", "JAVA-1").rank(0).card();
        Card api = child("JAVA-3", "JAVA-1").rank(1).card();
        Card owner = child("JAVA-4", "JAVA-1").rank(9).tags(EpicCheckpoints.CONTRACT_TAG).card();

        assertThat(keys(EpicCheckpoints.of("JAVA-1", List.of(e, ui, api, owner), List.of(blocks(api, ui)))))
                .containsExactly("JAVA-4", "JAVA-3", "JAVA-2");
    }

    @Test
    void withoutAContractOwnerTheOrderIsTodays() {
        Card e = epic("JAVA-1").card();
        Card second = child("JAVA-2", "JAVA-1").rank(2).card();
        Card first = child("JAVA-3", "JAVA-1").rank(1).card();
        assertThat(keys(EpicCheckpoints.of("JAVA-1", List.of(e, second, first), List.of())))
                .containsExactly("JAVA-3", "JAVA-2");
    }

    @Test
    void anEpicsCardLeavesRefineOnlyWithATestablePlan() {
        assertThatThrownBy(() -> exit(Category.FEATURE, FROM_EPIC, HEAD + "Do the thing."))
                .hasMessageContaining("Contract:, Conditions:, Error modes:, Test specs:, Acceptance:");
        assertThatThrownBy(() -> exit(Category.FEATURE, FROM_EPIC, TESTABLE.replace("?", ".")))
                .hasMessageContaining("asks no Yes/No question");
        assertThatCode(() -> exit(Category.FEATURE, FROM_EPIC, TESTABLE)).doesNotThrowAnyException();
    }

    @Test
    void aStandaloneCardTheTestCardAndASpikeKeepTheShortPlan() {
        assertThatCode(() -> exit(Category.FEATURE, OWN, HEAD + "Do the thing.")).doesNotThrowAnyException();
        assertThatCode(() -> exit(Category.TESTING, FROM_EPIC, HEAD + "Run the cascade."))
                .doesNotThrowAnyException();
        assertThatCode(() -> exit(Category.SPIKE, FROM_EPIC, HEAD + "Find out.")).doesNotThrowAnyException();
    }

    private static void exit(Category category, GoverningWorkflow governing, String plan) {
        PlanContract.requireExit(Executor.AI, category, Status.REFINE, Status.TODO, governing, List.of(), plan);
    }
}
