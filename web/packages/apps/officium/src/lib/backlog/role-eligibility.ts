// Which roles and models a card gets, computed from a matrix (JAVA-294, JAVA-915), and the path a card takes through the
// board (JAVA-1628: the study sheets' worked examples). Pure, with type-only imports, so `scripts/test/officium-*.test.mjs`
// runs it under plain `node --test` (role-config.ts imports JSON, which only the bundler reads). role-config.ts re-exports
// the first half. The examples' specimens are passed in: this module imports nothing at run time.
import type { ModRules } from "./mod-types";
import type { Specimen } from "../study/specimens";
import type { Category, Phase, RoleMatrix, RunConfig, Signal, SpikeSubtype, Status } from "./types";

export const SIGNAL_ORDER: readonly Signal[] = [
  "touches-auth-permissions-or-personal-data",
  "touches-ui",
  "touches-hot-paths-or-heavy-queries",
  "touches-data-schema",
  "touches-infrastructure",
];

/** What `Phase.of(Status)` says on the server: the phase a status asks for, or none for Done and Rejected. */
export function phaseOf(status: Status): string | null {
  switch (status) {
    case "todo":
    case "doing":
      return "action";
    case "done":
    case "rejected":
      return null;
    default:
      return status;
  }
}

/** `RoleMatrix.eligible` over a project's effective matrix, for the in-memory repository. */
export function eligibleRolesUnder(
  matrix: RoleMatrix,
  category: Category | null,
  subtype: SpikeSubtype | null,
  status: Status,
  signals: readonly Signal[],
): string[] {
  const phase = phaseOf(status) as Phase | null;
  if (!phase) return [];
  const present = SIGNAL_ORDER.filter((s) => signals.includes(s));
  const roles = new Set<string>();
  if (category) {
    // `RoleMatrix.rowFor`: a ux-ui spike reads its own row; a signal adds roles, never picks the row.
    const row = category === "spike" && subtype === "ux-ui" ? "spike/ux-ui" : category;
    for (const role of matrix.categories[row]?.[phase] ?? []) roles.add(role);
  }
  for (const signal of present) for (const role of matrix.signals[signal]?.[phase] ?? []) roles.add(role);
  return [...roles];
}

/** A cell's or role's own config without its nested roles; the provider travels only when the cell names one (JAVA-2227). */
function plainRun(run: RunConfig): RunConfig {
  return run.provider ? { provider: run.provider, model: run.model, effort: run.effort } : { model: run.model, effort: run.effort };
}

/** `RoleMatrix.runConfig` and `runConfigs` (JAVA-915): the category cell's model and effort in the
 *  status's phase, and each eligible role's (its override in that cell, else the cell's). */
export function runConfigsUnder(
  matrix: RoleMatrix,
  category: Category | null,
  subtype: SpikeSubtype | null,
  status: Status,
  signals: readonly Signal[],
): { runConfig: RunConfig | null; runConfigs: Record<string, RunConfig> } {
  const phase = phaseOf(status) as Phase | null;
  const cell = phase && category ? matrix.runs?.[category === "spike" && subtype === "ux-ui" ? "spike/ux-ui" : category]?.[phase] : null;
  if (!cell) return { runConfig: null, runConfigs: {} };
  const runConfigs: Record<string, RunConfig> = {};
  for (const role of eligibleRolesUnder(matrix, category, subtype, status, signals)) {
    const own = cell.roles?.[role];
    runConfigs[role] = plainRun(own ?? cell);
  }
  return { runConfig: plainRun(cell), runConfigs };
}

/** The status each phase is worked in: `To do` stands for the Action phase (`phaseOf`). */
export const WALK_PHASES: readonly { phase: Phase; status: Status }[] = [
  { phase: "refine", status: "refine" },
  { phase: "action", status: "todo" },
  { phase: "ready", status: "ready" },
  { phase: "review", status: "review" },
  { phase: "deploy", status: "deploy" },
];

export interface WalkPhase {
  phase: Phase;
  roles: string[];
  runConfig: RunConfig | null;
  runConfigs: Record<string, RunConfig>;
}

/** The phases a specimen passes through, in order, with the roles of each. A phase no role takes is left out. */
export function walkOf(specimen: Specimen, matrix: RoleMatrix): WalkPhase[] {
  return WALK_PHASES.map(({ phase, status }) => {
    const roles = eligibleRolesUnder(matrix, specimen.category, specimen.subtype, status, specimen.signals);
    const { runConfig, runConfigs } = runConfigsUnder(matrix, specimen.category, specimen.subtype, status, specimen.signals);
    return { phase, roles, runConfig, runConfigs };
  }).filter((p) => p.roles.length > 0);
}

/** The phase where the table names a role most often: the one its example is chosen to show. */
export function mainPhaseOf(role: string, matrix: RoleMatrix): Phase {
  let best: Phase = WALK_PHASES[0].phase;
  let most = -1;
  for (const { phase } of WALK_PHASES) {
    const count = Object.values(matrix.categories).filter((row) => row[phase]?.includes(role)).length;
    if (count > most) {
      best = phase;
      most = count;
    }
  }
  return best;
}

/** The specimen for a category (a spike without a subtype is a technical one, as the board counts it), or none. */
export function specimenForCategory<T extends Specimen>(specimens: readonly T[], category: Category, subtype: SpikeSubtype | null): T | null {
  const wanted = category === "spike" ? (subtype ?? "technical") : null;
  return specimens.find((s) => s.category === category && s.subtype === wanted) ?? null;
}

/** A card whose path holds the role, in the role's main phase when one does, else in any phase. */
export function specimenForRole<T extends Specimen>(specimens: readonly T[], role: string, matrix: RoleMatrix): T | null {
  const main = mainPhaseOf(role, matrix);
  const holds = (specimen: T, phase: Phase | null) =>
    walkOf(specimen, matrix).some((p) => (phase === null || p.phase === phase) && p.roles.includes(role));
  return specimens.find((s) => holds(s, main)) ?? specimens.find((s) => holds(s, null)) ?? null;
}

/** How a mod's sheet shows it on a card. A mod a role requires is shown on that role's path; any other is shown as a
 *  mod a work profile mounts on a bug, the same sentence for every such mod (the catalog grows without this app). */
export type ModExample<T extends Specimen> =
  | { kind: "required"; mod: string; roles: string[]; phase: Phase; specimen: T }
  | { kind: "mounted"; mod: string; specimen: T };

export function modExample<T extends Specimen>(specimens: readonly T[], mod: string, rules: ModRules, matrix: RoleMatrix): ModExample<T> {
  const roles = Object.keys(rules.requiredByRole).filter((role) => rules.requiredByRole[role].includes(mod));
  const specimen = roles.length ? specimenForRole(specimens, roles[0], matrix) : null;
  if (specimen) {
    const phase = walkOf(specimen, matrix).find((p) => p.roles.includes(roles[0]))?.phase ?? "action";
    return { kind: "required", mod, roles, phase, specimen };
  }
  return { kind: "mounted", mod, specimen: specimenForCategory(specimens, "bug", null) as T };
}
