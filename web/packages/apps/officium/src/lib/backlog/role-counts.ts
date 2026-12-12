import { PHASES } from "./role-matrix";
import type { Phase } from "./types";

/** How many of the listed roles work each phase most, in phase order (the roles reference's chart and status line). */
export function roleCountsByPhase(roles: readonly string[], phaseOf: (role: string) => Phase | null): { phase: Phase; count: number }[] {
  return PHASES.map((phase) => ({ phase, count: roles.filter((role) => phaseOf(role) === phase).length }));
}
