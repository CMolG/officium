package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-1524: what Claude Standard and Claude Eco give each cell of the matrix, and their Codex twins. */
class WorkProfilesTest {

    private static RunConfig run(WorkProfile profile, Category category, Status status) {
        return profile.matrix().runConfig(category, null, status).orElseThrow();
    }

    @Test
    void standardIsOfficiumsDefaultsAsTheyAre() {
        WorkProfile standard = WorkProfiles.builtin(WorkProfiles.STANDARD).orElseThrow();

        assertThat(standard.builtin()).isTrue();
        Map<String, Object> wire = new java.util.LinkedHashMap<>(standard.matrix().toWire());
        wire.remove("mods");
        Map<String, Object> defaults = new java.util.LinkedHashMap<>(RoleMatrix.defaults().toWire());
        defaults.remove("mods");
        assertThat(wire).isEqualTo(defaults);
    }

    @Test
    void standardMountsTheRuleEnforcerOnEveryReviewCellAndNowhereElse() {
        RoleMatrix matrix = WorkProfiles.builtin(WorkProfiles.STANDARD).orElseThrow().matrix();

        for (Category category : Category.values()) {
            assertThat(matrix.cellMods(category, null, Status.REVIEW, List.of())).containsExactly("rule-enforcer");
            assertThat(matrix.cellMods(category, null, Status.DOING, List.of())).isEmpty();
        }
        assertThat(WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow().matrix()
                .cellMods(Category.BUG, null, Status.REVIEW, List.of())).isEmpty();
    }

    @Test
    void ecoPlansOnOpusAtHighAndRunsEveryOtherPhaseOnSonnetSavingByEffort() {
        WorkProfile eco = WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow();

        for (Category category : Category.values()) {
            assertThat(run(eco, category, Status.REFINE)).as(category.wire())
                    .isEqualTo(new RunConfig("claude-opus-5-5", Effort.HIGH));
        }
        assertThat(run(eco, Category.FEATURE, Status.TODO))
                .isEqualTo(new RunConfig("claude-sonnet-5-5", Effort.MEDIUM));
        assertThat(run(eco, Category.BUG, Status.DOING)).isEqualTo(new RunConfig("claude-sonnet-5-5", Effort.MEDIUM));
        assertThat(run(eco, Category.FEATURE, Status.READY)).isEqualTo(new RunConfig("claude-sonnet-5-5", Effort.HIGH));
        assertThat(run(eco, Category.DOCUMENTATION, Status.REVIEW))
                .isEqualTo(new RunConfig("claude-sonnet-5-5", Effort.HIGH));
        assertThat(run(eco, Category.FEATURE, Status.DEPLOY))
                .isEqualTo(new RunConfig("claude-sonnet-5-5", Effort.LOW));
    }

    @Test
    void ecoKeepsSonnetWhereBuildingIsResearchOrSecurity() {
        WorkProfile eco = WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow();
        RunConfig high = new RunConfig("claude-sonnet-5-5", Effort.HIGH);

        assertThat(run(eco, Category.SPIKE, Status.DOING)).isEqualTo(high);
        assertThat(run(eco, Category.SECURITY, Status.TODO)).isEqualTo(high);
        assertThat(eco.matrix().runConfig(Category.SPIKE, SpikeSubtype.UX_UI, Status.DOING)).contains(high);
    }

    @Test
    void ecoChangesModelsOnlyNeverWhoWorksACard() {
        WorkProfile eco = WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow();

        assertThat(eco.matrix().eligible(Category.BUG, null, Status.REVIEW, List.of()))
                .isEqualTo(RoleMatrix.defaults().eligible(Category.BUG, null, Status.REVIEW, List.of()));
    }

    private static final String ASTRA = "gpt-6.2-astra";
    private static final String SOL = "gpt-6.2-sol";

    private static RunConfig codex(String model, Effort effort) {
        return new RunConfig("codex", model, effort);
    }

    @Test
    void everyAccountHasTheFourBuiltinsClaudeFirst() {
        assertThat(WorkProfiles.builtins()).extracting(WorkProfile::id)
                .containsExactly("claude-standard", "claude-eco", "codex-standard", "codex-eco");
        assertThat(WorkProfiles.builtins()).extracting(WorkProfile::name)
                .containsExactly("Claude Standard", "Claude Eco", "Codex Standard", "Codex Eco");
        assertThat(WorkProfiles.builtins()).allMatch(WorkProfile::builtin);
    }

    @Test
    void codexStandardIsTheDefaultsOnCodexOpusBecomingAstraAndSonnetSol() {
        WorkProfile standard = WorkProfiles.builtin(WorkProfiles.CODEX_STANDARD).orElseThrow();

        assertThat(run(standard, Category.FEATURE, Status.REFINE)).isEqualTo(codex(ASTRA, Effort.HIGH));
        assertThat(run(standard, Category.FEATURE, Status.DOING)).isEqualTo(codex(SOL, Effort.MEDIUM));
        assertThat(run(standard, Category.FEATURE, Status.READY)).isEqualTo(codex(ASTRA, Effort.HIGH));
        assertThat(run(standard, Category.FEATURE, Status.REVIEW)).isEqualTo(codex(ASTRA, Effort.HIGH));
        assertThat(run(standard, Category.FEATURE, Status.DEPLOY)).isEqualTo(codex(SOL, Effort.MEDIUM));
        assertThat(run(standard, Category.SPIKE, Status.DOING)).isEqualTo(codex(ASTRA, Effort.HIGH));
        assertThat(run(standard, Category.SECURITY, Status.TODO)).isEqualTo(codex(ASTRA, Effort.HIGH));
        assertThat(standard.matrix().runConfig(Category.SPIKE, SpikeSubtype.UX_UI, Status.DOING))
                .contains(codex(ASTRA, Effort.HIGH));
        assertThat(run(standard, Category.DOCUMENTATION, Status.REVIEW)).isEqualTo(codex(SOL, Effort.MEDIUM));
        assertThat(standard.matrix().runs().resolve(RunMatrix.WORKFLOW, Phase.REFINE, null))
                .contains(codex(ASTRA, Effort.HIGH));
    }

    @Test
    void codexStandardMirrorsClaudeStandardCellForCellAndMountsTheSameMods() {
        RunMatrix claude = WorkProfiles.builtin(WorkProfiles.STANDARD).orElseThrow().matrix().runs()
                .overlay(RoleMatrix.defaults().runs());
        RoleMatrix codex = WorkProfiles.builtin(WorkProfiles.CODEX_STANDARD).orElseThrow().matrix();

        claude.cells().forEach((row, byPhase) -> byPhase.forEach((phase, cell) -> {
            RunConfig twin = codex.runs().resolve(row, phase, null).orElseThrow();
            assertThat(twin.provider()).as(row + " " + phase).isEqualTo("codex");
            assertThat(twin.model()).as(row + " " + phase)
                    .isEqualTo(cell.config().model().contains("opus") ? ASTRA : SOL);
        }));
        for (Category category : Category.values()) {
            assertThat(codex.cellMods(category, null, Status.REVIEW, List.of())).containsExactly("rule-enforcer");
            assertThat(codex.cellMods(category, null, Status.DOING, List.of())).isEmpty();
        }
    }

    @Test
    void codexEcoPlansOnAstraAtHighAndRunsEveryOtherPhaseOnSolSavingByEffort() {
        WorkProfile eco = WorkProfiles.builtin(WorkProfiles.CODEX_ECO).orElseThrow();

        for (Category category : Category.values()) {
            assertThat(run(eco, category, Status.REFINE)).as(category.wire()).isEqualTo(codex(ASTRA, Effort.HIGH));
        }
        assertThat(run(eco, Category.FEATURE, Status.TODO)).isEqualTo(codex(SOL, Effort.MEDIUM));
        assertThat(run(eco, Category.BUG, Status.DOING)).isEqualTo(codex(SOL, Effort.MEDIUM));
        assertThat(run(eco, Category.FEATURE, Status.READY)).isEqualTo(codex(SOL, Effort.HIGH));
        assertThat(run(eco, Category.DOCUMENTATION, Status.REVIEW)).isEqualTo(codex(SOL, Effort.HIGH));
        assertThat(run(eco, Category.FEATURE, Status.DEPLOY)).isEqualTo(codex(SOL, Effort.LOW));
        assertThat(run(eco, Category.SPIKE, Status.DOING)).isEqualTo(codex(SOL, Effort.HIGH));
        assertThat(run(eco, Category.SECURITY, Status.TODO)).isEqualTo(codex(SOL, Effort.HIGH));
        assertThat(eco.matrix().runs().resolve(RunMatrix.WORKFLOW, Phase.REFINE, null))
                .contains(codex(ASTRA, Effort.HIGH));
        assertThat(eco.matrix().cellMods(Category.BUG, null, Status.REVIEW, List.of())).isEmpty();
    }

    @Test
    void codexEcoMirrorsClaudeEcoCellForCellAndChangesModelsOnly() {
        RoleMatrix claude = WorkProfiles.builtin(WorkProfiles.ECO).orElseThrow().matrix();
        RoleMatrix codex = WorkProfiles.builtin(WorkProfiles.CODEX_ECO).orElseThrow().matrix();

        claude.runs().cells().forEach((row, byPhase) -> byPhase.forEach((phase, cell) -> {
            RunConfig twin = codex.runs().resolve(row, phase, null).orElseThrow();
            Effort capped = cell.config().effort().ordinal() > Effort.HIGH.ordinal()
                    ? Effort.HIGH
                    : cell.config().effort();
            assertThat(twin.effort()).as(row + " " + phase).isEqualTo(capped);
            assertThat(twin.model()).isEqualTo(cell.config().model().contains("opus") ? ASTRA : SOL);
        }));
        assertThat(codex.eligible(Category.BUG, null, Status.REVIEW, List.of()))
                .isEqualTo(RoleMatrix.defaults().eligible(Category.BUG, null, Status.REVIEW, List.of()));
    }

    @Test
    void everyCodexCellIsOneTheProviderCatalogAccepts() {
        ProviderCatalog catalog = ProviderCatalog.seeded();

        for (String id : List.of(WorkProfiles.CODEX_STANDARD, WorkProfiles.CODEX_ECO)) {
            WorkProfiles.builtin(id).orElseThrow().matrix().runs().validate(catalog);
        }
    }

    @Test
    void codexEcoBuildsOnSolOnlyAndTheClaudeProfilesKeepTheirRule() {
        assertThat(WorkProfiles.allows(WorkProfiles.CODEX_ECO, SOL)).isTrue();
        assertThat(WorkProfiles.allows(WorkProfiles.CODEX_ECO, ASTRA)).isFalse();
        assertThat(WorkProfiles.allows(WorkProfiles.CODEX_STANDARD, ASTRA)).isTrue();
        assertThat(WorkProfiles.allows(WorkProfiles.ECO, "claude-sonnet-5-5")).isTrue();
        assertThat(WorkProfiles.allows(WorkProfiles.ECO, "claude-opus-5-5")).isFalse();
        assertThat(WorkProfiles.allows(WorkProfiles.STANDARD, "claude-opus-5-5")).isTrue();
    }

    @Test
    void anIdIsKebabCaseAndANameIsShort() {
        assertThat(WorkProfile.requireId("my-cheap-profile")).isEqualTo("my-cheap-profile");
        assertThatThrownBy(() -> WorkProfile.requireId("My Profile")).isInstanceOfSatisfying(OfficiumException.class,
                ex -> assertThat(ex.code()).isEqualTo("invalid_profile_id"));
        assertThatThrownBy(() -> WorkProfile.requireName("  ")).isInstanceOfSatisfying(OfficiumException.class,
                ex -> assertThat(ex.code()).isEqualTo("invalid_profile_name"));
    }
}
