package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** card://JAVA-1925: where a market item may land in a project's action matrix, one rule for the dialog and the server. */
class ImportFitTest {

    private static PhaseFit at(List<PhaseFit> fits, Phase phase) {
        return fits.stream().filter(fit -> fit.phase() == phase).findFirst().orElseThrow();
    }

    @Test
    void aReviewRoleFitsReviewAndSaysWhyItFitsNoOtherPhase() {
        List<PhaseFit> fits = ImportFit.of(MatrixOptionKind.ROLE, Set.of(Phase.REVIEW));
        assertThat(fits).hasSize(Phase.values().length);
        assertThat(at(fits, Phase.REVIEW).fits()).isTrue();
        assertThat(at(fits, Phase.REVIEW).why()).isEqualTo("Beside the roles Review has, as an option");
        assertThat(at(fits, Phase.ACTION).fits()).isFalse();
        assertThat(at(fits, Phase.ACTION).why()).isEqualTo("Not a match: it is a review role");
    }

    @Test
    void aStepFitsActionOnly() {
        List<PhaseFit> fits = ImportFit.of(MatrixOptionKind.STEP, Set.of(Phase.ACTION));
        assertThat(fits.stream().filter(PhaseFit::fits).map(PhaseFit::phase)).containsExactly(Phase.ACTION);
        assertThat(at(fits, Phase.REVIEW).why()).isEqualTo("Not a match: it is an action step");
    }

    @Test
    void aModFitsTheSumOfThePhasesItsRolesWork() {
        List<PhaseFit> fits = ImportFit.of(MatrixOptionKind.MOD, Set.of(Phase.REVIEW, Phase.ACTION));
        assertThat(fits.stream().filter(PhaseFit::fits).map(PhaseFit::phase))
                .containsExactly(Phase.ACTION, Phase.REVIEW);
        assertThat(at(fits, Phase.READY).why()).isEqualTo("Not a match: it attaches to action and review roles");
    }

    @Test
    void anItemThatDeclaresNoPhaseFitsNowhereAndSaysSo() {
        List<PhaseFit> fits = ImportFit.of(MatrixOptionKind.ROLE, Set.of());
        assertThat(fits).noneMatch(PhaseFit::fits);
        assertThat(fits).allMatch(fit -> fit.why().equals("Not a match: it declares no phase"));
    }

    @Test
    void aWireKindOutsideRoleModAndStepIsRefused() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> MatrixOptionKind.fromWire("flow"))
                .isInstanceOf(OfficiumException.class);
        assertThat(MatrixOptionKind.fromWire("mod")).isEqualTo(MatrixOptionKind.MOD);
    }
}
