export const dimensions = [
  "Functionality", "User experience", "Design", "Responsiveness", "Performance",
  "Accessibility", "Architecture", "Reliability", "Security", "Business", "AI efficiency",
] as const;

type Metric = {
  dimension: (typeof dimensions)[number];
  name: string;
  unit: string;
  value: number;
  target: number;
  better: "higher" | "lower";
  critical: boolean;
  evidence: string;
};
type Benchmark = {
  revision: string;
  route: string;
  device: string;
  engine: string;
  fixture: string;
  metrics: Metric[];
};

const scenario = ["route", "device", "engine", "fixture"] as const;
const label = (v: unknown): v is string => typeof v === "string" && v.trim().length > 0 && v.length <= 512;
const object = (v: unknown): v is Record<string, unknown> => !!v && typeof v === "object" && !Array.isArray(v);
const id = (m: Metric) => JSON.stringify([m.dimension, m.name]);

function validate(v: unknown): asserts v is Benchmark {
  if (!object(v) || !scenario.every((k) => label(v[k])) || !label(v.revision) ||
      !Array.isArray(v.metrics) || v.metrics.length > 100) throw Error("Check the benchmark details and metric count.");
  const ids = new Set<string>();
  for (const m of v.metrics) {
    if (!m || !dimensions.includes(m.dimension) || ![m.name, m.unit, m.evidence].every(label) ||
        !["higher", "lower"].includes(m.better) || typeof m.critical !== "boolean" ||
        !Number.isFinite(m.value) || m.value < 0 || !Number.isFinite(m.target) || m.target <= 0 ||
        ids.has(id(m))) throw Error("Each metric needs a unique name, a value, a positive target and supporting evidence.");
    ids.add(id(m));
  }
}

const score = (m: Metric) => 100 * Math.min(1, m.better === "higher" ? m.value / m.target : m.target / m.value);
const mean = (values: number[]) => values.reduce((sum, n) => sum + n, 0) / values.length;
const round = (n: number) => Math.round(n * 10) / 10;

function compareRow(a: Metric | undefined, b: Metric | undefined) {
  const metric = a ?? b!;
  const { dimension, name, unit, critical, target, better } = metric;
  if (a && b && (a.unit !== b.unit || a.target !== b.target || a.better !== b.better || a.critical !== b.critical))
    throw Error("Use the same units, targets, direction and critical checks in both runs.");
  const before = a && b ? score(a) : null;
  const after = a && b ? score(b) : null;
  const delta = after !== null && before !== null ? round(after - before) : null;
  const direction = !a || !b ? "unknown" : a.value === b.value ? "unchanged" :
    (b.value > a.value) === (better === "higher") ? "improved" : "regressed";
  const missed = !!b && (better === "higher" ? b.value < target : b.value > target);
  return { dimension, name, unit, target, better, critical, before, after, delta, direction, missed,
    blocked: critical && (missed || direction === "regressed"),
    previous: a?.value, current: b?.value, evidence: [a?.evidence, b?.evidence] };
}

/** Compare like for like. Each measured dimension has one vote. A missing result never contributes a zero. */
export function compareIncrement(input: unknown, project: string) {
  if (!object(input) || !label(project) || input.project !== project || !label(input.goal))
    throw Error("Choose a comparison for this project with a product goal.");
  const { baseline, current, goal } = input;
  validate(baseline);
  validate(current);
  if (scenario.some((k) => baseline[k] !== current[k]) || baseline.revision === current.revision)
    throw Error("Compare different revisions on the same route, device, engine and test data.");
  const first = new Map(baseline.metrics.map((m) => [id(m), m]));
  const last = new Map(current.metrics.map((m) => [id(m), m]));
  const keys = new Set([...first.keys(), ...last.keys()]);
  const rows = [...keys].map((k) => compareRow(first.get(k), last.get(k)));
  const groups = dimensions.map((dimension) => {
    const metrics = rows.filter((m) => m.dimension === dimension);
    const paired = metrics.filter((m) => m.after !== null);
    const before = paired.length ? mean(paired.map((m) => m.before!)) : null;
    const after = paired.length ? mean(paired.map((m) => m.after!)) : null;
    const loss = Math.min(0, ...metrics.map((m) => m.delta ?? 0));
    const priority = metrics.some((m) => m.blocked) ? 0 :
      metrics.some((m) => m.direction === "regressed" || m.missed) ? 1 :
      metrics.length ? 2 : 3;
    return { dimension, metrics, before, after, loss, priority };
  });
  groups.sort((a, b) => a.priority - b.priority || a.loss - b.loss);
  const measured = groups.filter((g) => g.after !== null);
  const coverage = measured.length;
  const quality = measured.filter((g) => g.dimension !== "Business");
  const before = quality.length ? round(mean(quality.map((g) => g.before!))) : null;
  const after = quality.length ? round(mean(quality.map((g) => g.after!))) : null;
  const delta = after !== null && before !== null ? round(after - before) : null;
  const verdict = rows.some((r) => r.blocked) ? "blocked" :
    coverage < dimensions.length || rows.some((r) => r.direction === "unknown") ? "incomplete" :
    rows.some((r) => r.direction === "regressed" || r.missed) ? "review" : "passed";
  return { project, goal, baseline, current, rows, groups, coverage, before, after, delta, verdict } as const;
}
