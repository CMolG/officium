package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2187: the server's draft passes the same check a written workflow does and changes nothing the matrix says. */
class MatrixWorkflowTest {

    private static final RoleMatrix MATRIX = RoleMatrix.defaults();
    private static final ModRules RULES = new ModRules(Map.of(), Map.of());

    @Test
    void everyRowDraftsAWorkflowThatValidatesAndKeepsTheMatrixsRoleRunAndMods() {
        for (String row : RoleMatrix.rowKeys()) {
            Category category = Category.fromWire(row.equals(RoleMatrix.SPIKE_UX_UI) ? "spike" : row);
            SpikeSubtype subtype = row.equals(RoleMatrix.SPIKE_UX_UI) ? SpikeSubtype.UX_UI : null;
            CardWorkflow workflow = MatrixWorkflow.draft(MATRIX, RULES, category, subtype, List.of()).orElseThrow();

            assertThat(CardWorkflow.validate(workflow.wire(), MATRIX, RULES, category, subtype, List.of()))
                    .isEqualTo(workflow);
            for (Phase phase : workflow.phases().keySet()) {
                String role = MATRIX.eligible(category, subtype, phase.status(), List.of()).get(0);
                assertThat(workflow.pick(phase).orElseThrow().role()).isEqualTo(role);
                assertThat(CardRoles.runConfigs(MATRIX, category, subtype, phase.status(), List.of(), workflow))
                        .isEqualTo(Map.of(role, MATRIX.runConfigs(category, subtype, phase.status(), List.of())
                                .get(role)));
                assertThat(CardRoles.mods(MATRIX, RULES, category, subtype, phase.status(), List.of(), workflow,
                        ignored -> {
                        }).getOrDefault(role, List.of()))
                        .isEqualTo(MATRIX.modsByRole(category, subtype, phase.status(), List.of(), RULES,
                                ignored -> {
                                }).getOrDefault(role, List.of()));
            }
        }
    }

    @Test
    void aSignalAddsItsRolesToTheDraftedPhase() {
        CardWorkflow workflow = MatrixWorkflow.draft(MATRIX, RULES, Category.FEATURE, null, List.of(Signal.TOUCHES_UI))
                .orElseThrow();

        assertThat(CardWorkflow.validate(workflow.wire(), MATRIX, RULES, Category.FEATURE, null,
                List.of(Signal.TOUCHES_UI))).isEqualTo(workflow);
    }

    @Test
    void aRoleRequiredModIsLeftOutOfThePickSoTheRolesFloorIsNotCountedTwice() {
        String role = MATRIX.eligible(Category.BUG, null, Status.TODO, List.of()).get(0);
        ModRules rules = new ModRules(Map.of(role, List.of("self-review")), Map.of());

        CardWorkflow workflow = MatrixWorkflow.draft(MATRIX, rules, Category.BUG, null, List.of()).orElseThrow();

        assertThat(workflow.pick(Phase.ACTION).orElseThrow().mods()).doesNotContain("self-review");
    }

    @Test
    void aCardWithNoCategoryDraftsNothing() {
        assertThat(MatrixWorkflow.draft(MATRIX, RULES, null, null, List.of())).isEmpty();
    }

    @Test
    void anEpicDraftHasItsOwnPhasesAndTheRowsPartAndExtendingKeepsWhatIsWritten() {
        CardWorkflow epic = MatrixWorkflow.draftEpic(MATRIX, RULES, "feature");

        assertThat(epic.phases()).isNotEmpty();
        assertThat(epic.part("feature")).isPresent();
        assertThat(MatrixWorkflow.extend(epic, MATRIX, RULES, "feature")).isSameAs(epic);

        CardWorkflow extended = MatrixWorkflow.extend(epic, MATRIX, RULES, "bug");
        assertThat(extended.part("feature")).isEqualTo(epic.part("feature"));
        assertThat(extended.part("bug")).isPresent();
        assertThat(extended.phases()).isEqualTo(epic.phases());
    }
}
