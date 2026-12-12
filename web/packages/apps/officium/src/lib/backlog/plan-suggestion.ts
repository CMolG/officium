/** The step an action plan is offered when it has none for the changelog (card://JAVA-2400). */
export const CHANGELOG_STEP = "Write the changelog entry";

/** Whether to offer the step: the plan has text, and no line of it already speaks of the changelog. */
export function suggestsChangelogStep(plan: string): boolean {
  return plan.trim() !== "" && !/changelog/i.test(plan);
}

/** The plan with the step kept as its last line: the next number when the plan's steps are numbered, else a bullet. */
export function withChangelogStep(plan: string): string {
  const body = plan.trimEnd();
  const last = [...body.matchAll(/^\s*(\d+)\.\s/gm)].at(-1);
  const bullet = last ? `${Number(last[1]) + 1}.` : "-";
  return `${body}\n${bullet} ${CHANGELOG_STEP}\n`;
}
