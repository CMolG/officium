package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The work profiles every account has (card://JAVA-1524). Claude Standard is Officium's defaults as they are: Opus
 * plans, reviews and analyses, Sonnet builds and deploys. Claude Eco is the cheapest distribution the owner set:
 * it plans on Opus 5.5 at high (card://JAVA-2091, owner, 2026-11-07), and every other phase runs on Sonnet 5.5,
 * saving by effort only: it analyses and reviews at high, builds at medium and deploys at low. The cells whose
 * building is research or security (spike, its ux-ui subtype, security) build at high. Eco built and deployed on
 * Haiku 5.5 until card://JAVA-1884 (owner, 2026-10-27): in epic mode one implementer session sweeps a whole epic, and
 * Haiku gave up after a few commits, so the epic took a session per checkpoint. Eco planned on Sonnet 5.5 at xhigh
 * until JAVA-2091.
 * Standard also mounts the rule-enforcer mod on every Review cell (card://JAVA-1569), so a review walks the rules.
 *
 * <p>Codex Standard and Codex Eco are the same two distributions on the Codex provider (card://JAVA-2227): GPT-6.2
 * Astra, the account's most capable model, stands where Opus does, and GPT-6.2 Sol, its fast everyday model, where
 * Sonnet does. Codex takes no effort above high (the launcher refuses one, card://JAVA-2229), so an xhigh or max cell
 * is high there. Codex Standard is derived from the defaults, so it follows them; Codex Eco is Claude Eco's cells
 * with the same swap. Both set the workflow row too, so a project on a Codex profile never needs a Claude session.
 */
public final class WorkProfiles {

    public static final String STANDARD = "claude-standard";
    public static final String ECO = "claude-eco";
    public static final String CODEX_STANDARD = "codex-standard";
    public static final String CODEX_ECO = "codex-eco";

    static final String SONNET = "claude-sonnet-5-5";
    static final String OPUS = "claude-opus-5-5";
    static final String RULE_ENFORCER = "rule-enforcer";
    /** Codex's stand-ins: Astra for Opus, Sol for Sonnet, Luna for Haiku (the models its catalog lists). */
    static final String ASTRA = "gpt-6.2-astra";
    static final String SOL = "gpt-6.2-sol";
    static final String LUNA = "gpt-6-luna";

    static final Set<String> CRITICAL_ACTION = Set.of(Category.SPIKE.wire(), RoleMatrix.SPIKE_UX_UI,
            Category.SECURITY.wire());

    private WorkProfiles() {
    }

    /** The built-ins, Standard first, as an account that never edited them sees them. */
    public static List<WorkProfile> builtins() {
        return List.of(
                new WorkProfile(STANDARD, "Claude Standard", true, standard(), 0, Instant.EPOCH),
                new WorkProfile(ECO, "Claude Eco", true, eco(), 0, Instant.EPOCH),
                new WorkProfile(CODEX_STANDARD, "Codex Standard", true, codexStandard(), 0, Instant.EPOCH),
                new WorkProfile(CODEX_ECO, "Codex Eco", true, codexEco(), 0, Instant.EPOCH));
    }

    public static Optional<WorkProfile> builtin(String id) {
        return builtins().stream().filter(profile -> profile.id().equals(id)).findFirst();
    }

    public static boolean isBuiltin(String id) {
        return builtin(id).isPresent();
    }

    /** Whether a build cell of {@code profileId} may be asked to run {@code model}: Eco builds on Sonnet only
     *  (JAVA-1884), and Codex Eco on Sol only. The tally asks only build cells, so the Opus or Astra planning
     *  (JAVA-2091) does not enter it. */
    public static boolean allows(String profileId, String model) {
        if (ECO.equals(profileId)) {
            return SONNET.equals(model);
        }
        return !CODEX_ECO.equals(profileId) || SOL.equals(model);
    }

    /** Standard's overlay: Officium's defaults, with the rule-enforcer mod on every row's Review cell. */
    static RoleMatrix standard() {
        Map<String, Map<Phase, List<String>>> cells = new LinkedHashMap<>();
        for (String row : RoleMatrix.rowKeys()) {
            Map<Phase, List<String>> phases = new EnumMap<>(Phase.class);
            phases.put(Phase.REVIEW, List.of(RULE_ENFORCER));
            cells.put(row, phases);
        }
        return new RoleMatrix(Map.of(), Map.of(), RunMatrix.empty(), new ModMatrix(cells));
    }

    /** Eco's overlay: a run cell for every row and phase, roles left as Officium's defaults give them. */
    static RoleMatrix eco() {
        Map<String, Map<Phase, RunCell>> cells = new LinkedHashMap<>();
        for (String row : RoleMatrix.rowKeys()) {
            Map<Phase, RunCell> phases = new EnumMap<>(Phase.class);
            phases.put(Phase.REFINE, cell(OPUS, Effort.HIGH));
            phases.put(Phase.ACTION, cell(SONNET, CRITICAL_ACTION.contains(row) ? Effort.HIGH : Effort.MEDIUM));
            phases.put(Phase.READY, cell(SONNET, Effort.HIGH));
            phases.put(Phase.REVIEW, cell(SONNET, Effort.HIGH));
            phases.put(Phase.DEPLOY, cell(SONNET, Effort.LOW));
            cells.put(row, phases);
        }
        return new RoleMatrix(Map.of(), Map.of(), new RunMatrix(cells));
    }

    /**
     * Codex Standard's overlay: the defaults' run cells on Codex, workflow row included, and the rule-enforcer mod on
     * every Review cell like Claude Standard.
     */
    static RoleMatrix codexStandard() {
        Map<String, Map<Phase, RunCell>> cells = new LinkedHashMap<>();
        RoleMatrix.defaults().runs().cells().forEach((row, byPhase) -> {
            Map<Phase, RunCell> phases = new EnumMap<>(Phase.class);
            byPhase.forEach((phase, cell) -> phases.put(phase, onCodex(cell)));
            cells.put(row, phases);
        });
        return new RoleMatrix(Map.of(), Map.of(), new RunMatrix(cells), standard().mods());
    }

    /** Codex Eco's overlay: Claude Eco's cells with Astra for Opus and Sol for Sonnet, and the workflow row on Astra. */
    static RoleMatrix codexEco() {
        Map<String, Map<Phase, RunCell>> cells = new LinkedHashMap<>();
        eco().runs().cells().forEach((row, byPhase) -> {
            Map<Phase, RunCell> phases = new EnumMap<>(Phase.class);
            byPhase.forEach((phase, cell) -> phases.put(phase, onCodex(cell)));
            cells.put(row, phases);
        });
        cells.put(RunMatrix.WORKFLOW, new EnumMap<>(Map.of(Phase.REFINE, codexCell(ASTRA, Effort.HIGH))));
        return new RoleMatrix(Map.of(), Map.of(), new RunMatrix(cells));
    }

    private static RunCell cell(String model, Effort effort) {
        return RunCell.of(new RunConfig(model, effort));
    }

    private static RunCell codexCell(String model, Effort effort) {
        return RunCell.of(new RunConfig("codex", model, effort));
    }

    /** A Claude cell's Codex twin: the model by family, the effort capped at what Codex takes. */
    private static RunCell onCodex(RunCell cell) {
        Map<String, RunConfig> roles = new LinkedHashMap<>();
        cell.roles().forEach((role, run) -> roles.put(role, onCodex(run)));
        return new RunCell(onCodex(cell.config()), roles);
    }

    private static RunConfig onCodex(RunConfig run) {
        String model = run.model().contains("opus") ? ASTRA : run.model().contains("haiku") ? LUNA : SOL;
        Effort effort = run.effort() == Effort.XHIGH || run.effort() == Effort.MAX ? Effort.HIGH : run.effort();
        return new RunConfig("codex", model, effort);
    }
}
