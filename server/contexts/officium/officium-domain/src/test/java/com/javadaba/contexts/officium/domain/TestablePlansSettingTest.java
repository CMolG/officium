package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2847: with the project's {@code testablePlans} setting on, a plan leaving Refine is testable. */
class TestablePlansSettingTest {

    private static final GoverningWorkflow OWN = new GoverningWorkflow(new CardWorkflow(
            Map.of(Phase.REFINE, new CardWorkflow.Pick("tech-lead", List.of()))), null, false, "");
    private static final String HEAD = "Base: feat/cb\nRole: tech-lead\n";
    private static final String SECTIONS = """
            Contract: `Ledger.report(Report) -> Result`
            Conditions: a lower sequence never replaces a newer one
            Error modes: an impossible track is `invalid_params`
            Test specs: LedgerContract, two reports out of order
            Acceptance:
            - Does an older report landing late leave the newer one?
            """;
    private static final String CHECKED_STEPS = """
            1. Add the guard - check: `LedgerTest` fails red, then green
            2. Wire the resource
            Check: `ResourceTest` passes
            """;
    private static final String PLAN = HEAD + CHECKED_STEPS + SECTIONS;

    private static void exit(Category category, boolean on, boolean ui, String plan) {
        PlanContract.requireExit(Executor.AI, category, Status.REFINE, Status.TODO, OWN, List.of(), plan, on, ui);
    }

    @Test
    void aCompleteTestablePlanLeavesRefine() {
        assertThatCode(() -> exit(Category.ENHANCEMENT, true, false, PLAN)).doesNotThrowAnyException();
    }

    @Test
    void everyMissingSectionAndEveryStepWithoutACheckIsNamedAtOnce() {
        String plan = HEAD + "1. Add the guard\n2. Wire it - check: `T` passes\n3. Ship it\n4. Count it. Check: `U`\n"
                + "Contract: x\n";

        assertThatThrownBy(() -> exit(Category.BUG, true, false, plan))
                .hasMessageContaining("Conditions:, Error modes:, Test specs:, Acceptance:")
                .hasMessageContaining("step 1 (Add the guard) names no check")
                .hasMessageContaining("step 3 (Ship it) names no check")
                .hasMessageNotContaining("step 2")
                .hasMessageNotContaining("step 4");
    }

    @Test
    void aPlanWithNoNumberedStepIsNamed() {
        assertThatThrownBy(() -> exit(Category.FEATURE, true, false, HEAD + SECTIONS))
                .hasMessageContaining("no numbered steps");
    }

    @Test
    void aTouchesUiPlanAlsoNeedsStatesAndViewports() {
        assertThatThrownBy(() -> exit(Category.USER_STORY, true, true, PLAN))
                .hasMessageContaining("no `States:` line")
                .hasMessageContaining("no `Viewports:` line");
        assertThatCode(() -> exit(Category.USER_STORY, true, true,
                PLAN + "States: initial, empty, loading, error\nViewports: 1512x860, 390x844\n"))
                .doesNotThrowAnyException();
        assertThatCode(() -> exit(Category.USER_STORY, true, false, PLAN)).doesNotThrowAnyException();
    }

    @Test
    void theSettingOffChangesNothing() {
        assertThatCode(() -> exit(Category.FEATURE, false, true, HEAD + "Just prose.\n")).doesNotThrowAnyException();
    }

    @Test
    void otherCategoriesAreUntouchedBySetting() {
        for (Category category : Category.values()) {
            if (List.of(Category.FEATURE, Category.ENHANCEMENT, Category.BUG, Category.USER_STORY)
                    .contains(category) || category == Category.EPIC) {
                continue;
            }
            assertThatCode(() -> exit(category, true, true, HEAD + "Just prose.\n"))
                    .as(category.wire()).doesNotThrowAnyException();
        }
    }

    @Test
    void onlyTheRefineExitIsChecked() {
        assertThatCode(() -> PlanContract.requireExit(Executor.AI, Category.FEATURE, Status.TODO, Status.DOING, OWN,
                List.of(), HEAD + "Just prose.\n", true, true)).doesNotThrowAnyException();
    }

    @Test
    void anEpicsCardIsNotReportedTwice() {
        GoverningWorkflow inherited = new GoverningWorkflow(OWN.workflow(), "JAVA-1", true, "");

        assertThatThrownBy(() -> PlanContract.requireExit(Executor.AI, Category.FEATURE, Status.REFINE, Status.TODO,
                inherited, List.of(), HEAD + "1. Step\n", true, false))
                .satisfies(e -> org.assertj.core.api.Assertions
                        .assertThat(e.getMessage().split("action plan states no", -1))
                        .hasSize(2));
    }
}
