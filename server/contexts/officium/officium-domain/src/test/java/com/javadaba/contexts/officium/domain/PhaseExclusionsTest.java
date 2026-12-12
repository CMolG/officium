package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-2611: per-phase excluded mods, applied last, and the epic profile's phase placements. */
class PhaseExclusionsTest {

    private static final String IMPLEMENTER = "core-implementer";
    private static final String SELF_REVIEW = PhaseModDefaults.SELF_REVIEW;

    /** A project whose own matrix asks for self-review on the action cell of every card that touches the UI. */
    private static final RoleMatrix ASKS_FOR_IT = RoleMatrix.defaults().withMods(new ModMatrix(
            Map.of(Signal.TOUCHES_UI.wire(), Map.of(Phase.ACTION, List.of(SELF_REVIEW)))));

    private static List<String> implementerMods(RoleMatrix matrix, ModRules rules, CardWorkflow workflow) {
        return CardRoles.mods(matrix, rules, Category.FEATURE, null, Status.TODO, List.of(Signal.TOUCHES_UI), workflow,
                dropped -> {
                }).getOrDefault(IMPLEMENTER, List.of());
    }

    @Test
    void selfReviewStaysOutOfTheEpicActionPhaseWhenTheRoleTheSignalAndTheWorkflowAllAskForIt() {
        RoleMatrix epic = ImplementerMatrix.apply(ASKS_FOR_IT, IMPLEMENTER);
        ModRules roleRequiresIt = new ModRules(Map.of(IMPLEMENTER, List.of(SELF_REVIEW, "test-driven")), Map.of());
        CardWorkflow workflowAsks = new CardWorkflow(
                Map.of(Phase.ACTION, new CardWorkflow.Pick(IMPLEMENTER, List.of(SELF_REVIEW))), Map.of());

        assertThat(implementerMods(epic, roleRequiresIt, null)).contains("test-driven").doesNotContain(SELF_REVIEW);
        assertThat(implementerMods(epic, roleRequiresIt, workflowAsks)).contains("test-driven")
                .doesNotContain(SELF_REVIEW);
        assertThat(implementerMods(epic, ModRules.none(), workflowAsks)).doesNotContain(SELF_REVIEW);
    }

    @Test
    void aProjectThatWorksCardByCardKeepsWhatItAskedFor() {
        assertThat(CardRoles.mods(ASKS_FOR_IT, ModRules.none(), Category.FEATURE, null, Status.TODO,
                List.of(Signal.TOUCHES_UI), null, dropped -> {
                }).values()).anySatisfy(mods -> assertThat(mods).contains(SELF_REVIEW));
    }

    @Test
    void theExclusionIsThePhasesOnlyAndOtherPhasesKeepTheMod() {
        RoleMatrix epic = ImplementerMatrix.apply(RoleMatrix.defaults()
                .withMods(new ModMatrix(Map.of(Category.FEATURE.wire(), Map.of(Phase.REVIEW, List.of(SELF_REVIEW))))),
                IMPLEMENTER);
        assertThat(CardRoles.mods(epic, ModRules.none(), Category.FEATURE, null, Status.REVIEW, List.of(), null,
                dropped -> {
                }).values()).allSatisfy(mods -> assertThat(mods).contains(SELF_REVIEW));
    }

    @Test
    void theEpicProfilePlacesContractsAndTestsInRefineAndSpecialistsInReviewBySurface() {
        RoleMatrix epic = ImplementerMatrix.apply(RoleMatrix.defaults(), IMPLEMENTER);
        assertThat(epic.mods().cell(Category.FEATURE.wire(), Phase.REFINE)).contains("test-driven",
                "api-contract-first");
        assertThat(epic.mods().cell(Category.BUG.wire(), Phase.REFINE)).contains("test-driven")
                .doesNotContain("api-contract-first");
        assertThat(epic.mods().cell(Signal.TOUCHES_DATA_SCHEMA.wire(), Phase.REFINE)).contains("db-migrations-safe");
        assertThat(epic.mods().cell(Signal.TOUCHES_UI.wire(), Phase.REVIEW)).contains("a11y-enforcer");
        assertThat(epic.mods().cell(Signal.TOUCHES_AUTH_PERMISSIONS_OR_PERSONAL_DATA.wire(), Phase.REVIEW))
                .contains("security-hardened");
        assertThat(epic.mods().cell(Category.FEATURE.wire(), Phase.REVIEW)).contains("regression-sentinel");
        assertThat(epic.mods().cell(Category.SPIKE.wire(), Phase.REFINE)).isEmpty();
    }

    @Test
    void theExclusionsTravelOnTheWireAsTheReservedRowAndAnOverlayKeepsBothSides() {
        ModMatrix profile = new ModMatrix(Map.of()).excluding(Phase.ACTION, SELF_REVIEW);
        ModMatrix project = ModMatrix.fromWire(Map.of(ModMatrix.EXCLUDED_ROW, Map.of("review", List.of("web-vitals"))));
        ModMatrix both = profile.overlay(project);
        assertThat(both.excluded(Phase.ACTION)).containsExactly(SELF_REVIEW);
        assertThat(both.excluded(Phase.REVIEW)).containsExactly("web-vitals");
        @SuppressWarnings("unchecked")
        Map<String, Map<String, List<String>>> wire = (Map<String, Map<String, List<String>>>) (Map<?, ?>) both
                .toWire();
        assertThat(ModMatrix.fromWire(wire)).isEqualTo(both);
        assertThat(ModMatrix.empty().toWire()).doesNotContainKey(ModMatrix.EXCLUDED_ROW);
    }

    @Test
    void withoutExclusionsTheCompositionIsTodays() {
        // Rollback: a matrix with no exclusions composes exactly as before them.
        assertThat(new ModMatrix(Map.of()).without(Phase.ACTION, List.of(SELF_REVIEW, "a")))
                .containsExactly(SELF_REVIEW, "a");
    }
}
