import { parseCoverageReport, type CoverageReport } from "./coverage-report";

declare global {
  interface Window {
    /** A spec's own coverage artifacts by snapshot id; a null value is a snapshot with no coverage artifact. */
    __OFFICIUM_COVERAGE__?: Record<string, string | null>;
  }
}

const row = (path: string, language: string, lines: [number, number] | null, branches: [number, number] | null, extra: object = {}) =>
  lines
    ? { path, language, measured: true, reused: false, lines: { covered: lines[0], total: lines[1] }, branches: { covered: branches?.[0] ?? 0, total: branches?.[1] ?? 0 }, ...extra }
    : { path, language, measured: false, reused: false, reason: "budget", ...extra };

const mutant = (id: string, line: number, extra: object = {}) => ({ id, file: "src/lib/systema/coverage.ts", line, mutator: "ConditionalExpression", desc: "replaced the total check with false", ...extra });
const mutation = (score: number, baseline: number | null, survivors: object[]) => ({
  measured: true, score, killed: 40, survived: survivors.length, noCoverage: 2, timedOut: 1, generated: 50, survivors, ...(baseline === null ? {} : { baseline: { score: baseline } }),
});

const MEASURED = { measured: true };
const OFFICIUM = "packages/apps/officium";
const block = (id: string, file: string, start: number, end: number, other: { file: string; start: number; end: number; module: string }, module: string) =>
  ({ id, kind: "duplicated-block", module, file, start, end, lines: end - start + 1, other, debtMinutes: 5 });
const fn = (name: string, file: string, line: number, score: number) =>
  ({ id: `complexity:${file}#${name}`, kind: "complex-function", module: OFFICIUM, file, function: name, line, score, threshold: 15, debtMinutes: 5 + score - 15 });

const BASE = {
  version: 1,
  redSuites: 0,
  instruments: { duplication: MEASURED, "complexity-ts": MEASURED, "complexity-java": MEASURED },
  modules: [
    row("packages/ui", "ts", [900, 1000], [400, 500], { mutation: mutation(91, 91, [mutant("a1", 12)]), e2e: { lines: { covered: 300, total: 1000 } }, combined: { lines: { covered: 930, total: 1000 } }, combinedSource: "both" }),
    row(OFFICIUM, "ts", [640, 800], [210, 300], { mutation: mutation(85, 85, [mutant("o1", 30)]), duplication: { duplicatedLines: 24, totalLines: 800 } }),
    row("javadaba-api/contexts/officium", "java", [3900, 5000], [1100, 1600], { reused: true }),
    row("scripts", "node", [450, 500], [120, 160], { combined: { lines: { covered: 450, total: 500 } }, combinedSource: "unit" }),
    row("packages/sdk", "ts", null, null),
  ],
  findings: [{ id: "ratchet:packages/ui/src/big.tsx", kind: "ratchet", module: "packages/ui" }, { id: "dead-export:packages/sdk/src/a.ts#x", kind: "dead-export", module: "packages/sdk" }],
};

/** The sweep drops the officium app's lines from 80% to 70%. */
const SWEEP = {
  ...BASE,
  findings: [
    ...BASE.findings,
    fn("buildReport", "src/lib/systema/coverage.ts", 41, 22),
    block("dup-1:a", "src/lib/systema/coverage.ts", 10, 29, { file: "src/lib/systema/verdicts.ts", start: 55, end: 74, module: OFFICIUM }, OFFICIUM),
    block("dup-1:b", "src/lib/systema/verdicts.ts", 55, 74, { file: "src/lib/systema/coverage.ts", start: 10, end: 29, module: OFFICIUM }, OFFICIUM),
  ],
  modules: BASE.modules.map((m) => (m.path === OFFICIUM ? row(m.path, "ts", [560, 800], [210, 300], { duplication: { duplicatedLines: 64, totalLines: 800 }, mutation: mutation(62, 85, [mutant("o1", 30), mutant("o2", 44, { new: true, mutator: "NegateConditionals" }), mutant("o3", 71, { new: true })]) }) : m)) };

const DEMO: Record<string, string> = {
  "snap-sprint-5": JSON.stringify(BASE),
  "snap-sprint-5-tip": JSON.stringify(SWEEP),
  "snap-sprint-4": JSON.stringify(BASE),
};

/** The in-memory backend's report for a snapshot: what a spec set, else the demo; unknown ids have none. */
export function memoryCoverage(snapshotId: string): CoverageReport | null {
  const content = (window.__OFFICIUM_COVERAGE__ ?? DEMO)[snapshotId];
  return content ? parseCoverageReport(content) : null;
}
