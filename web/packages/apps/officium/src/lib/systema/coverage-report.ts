/**
 * The snapshot's `coverage-report` artifact (JAVA-1604) as the Coverage view reads it. A module that was not
 * measured is its own state with its reason: it is never 0 and never a last value (unless the collector reused an
 * identical content key, which the row says).
 */

export type Counts = { covered: number; total: number };

export type Survivor = { id: string; file: string; line: number; mutator: string; desc: string; isNew: boolean };

/** A module's mutation (JAVA-1611): the score, the base side's score and the mutants no test killed. */
export type MutationInfo = {
  score: number;
  baseline: number | null;
  killed: number;
  survived: number;
  noCoverage: number;
  timedOut: number;
  survivors: Survivor[];
  truncated: number;
};

/** One duplicated block location or complex function a module owns (JAVA-1612), with its technical debt in minutes. */
export type QualityFinding = {
  id: string;
  kind: "duplicated-block" | "complex-function";
  file: string;
  debtMinutes: number;
  line: number;
  other: { file: string; start: number; end: number } | null;
  start: number;
  end: number;
  fn: string;
  score: number;
  threshold: number;
};

export type Duplication = { duplicatedLines: number; totalLines: number };

export type ModuleRow = {
  path: string;
  language: string;
  measured: boolean;
  reused: boolean;
  reason: string | null;
  lines: Counts | null;
  branches: Counts | null;
  /** End-to-end line figure (JAVA-2730); null when that side was not measured, never 0. */
  e2e: Counts | null;
  /** The union of the unit and e2e line sets; `combinedSource` says which sides it holds. */
  combined: Counts | null;
  combinedSource: "both" | "unit" | "e2e" | null;
  ratchet: number;
  deadExports: number;
  mutation: MutationInfo | null;
  mutationReason: string | null;
  duplication: Duplication | null;
  /** Null when the instrument did not run: "not measured", never 0. */
  complexFunctions: number | null;
  /** The sum of the module's findings' minutes; null when the report carries no instruments. */
  debtMinutes: number | null;
  quality: QualityFinding[];
};

export type CoverageReport = { modules: ModuleRow[]; redSuites: number; truncated: number };

export type Figures = {
  line: number | null;
  branch: number | null;
  ratchet: number | null;
  deadExports: number | null;
  duplication: number | null;
  complexFunctions: number | null;
  debtMinutes: number | null;
};

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null && !Array.isArray(value);

function counts(value: unknown): Counts | null {
  if (!isRecord(value)) return null;
  const { covered, total } = value;
  return typeof covered === "number" && typeof total === "number" && total > 0 ? { covered, total } : null;
}

const num = (value: unknown) => (typeof value === "number" ? value : 0);

function survivorOf(value: unknown): Survivor[] {
  if (!isRecord(value) || typeof value.file !== "string") return [];
  return [{ id: String(value.id), file: value.file, line: num(value.line), mutator: String(value.mutator ?? ""), desc: String(value.desc ?? ""), isNew: value.new === true }];
}

/** A measured mutation block; a module nobody mutated is null and its reason is read separately. */
function mutationOf(value: unknown): MutationInfo | null {
  if (!isRecord(value) || value.measured !== true || typeof value.score !== "number") return null;
  const base = isRecord(value.baseline) && typeof value.baseline.score === "number" ? value.baseline.score : null;
  const survivors = Array.isArray(value.survivors) ? value.survivors.flatMap(survivorOf) : [];
  return {
    score: value.score,
    baseline: base,
    killed: num(value.killed),
    survived: num(value.survived),
    noCoverage: num(value.noCoverage),
    timedOut: num(value.timedOut),
    survivors,
    truncated: num(value.survivorsTruncated),
  };
}

function qualityOf(value: Record<string, unknown>): QualityFinding[] {
  if (value.kind !== "duplicated-block" && value.kind !== "complex-function") return [];
  const other = isRecord(value.other) && typeof value.other.file === "string" ? { file: value.other.file, start: num(value.other.start), end: num(value.other.end) } : null;
  return [{
    id: String(value.id), kind: value.kind, file: String(value.file ?? ""), debtMinutes: num(value.debtMinutes), line: num(value.line), other,
    start: num(value.start), end: num(value.end), fn: String(value.function ?? ""), score: num(value.score), threshold: num(value.threshold),
  }];
}

function duplicationOf(value: unknown): Duplication | null {
  if (!isRecord(value) || typeof value.duplicatedLines !== "number" || typeof value.totalLines !== "number") return null;
  return { duplicatedLines: value.duplicatedLines, totalLines: value.totalLines };
}

/** Whether every named instrument of the report ran; a report without instruments (older) measured none. */
function ran(instruments: unknown, ...ids: string[]): boolean {
  return isRecord(instruments) && ids.every((id) => isRecord(instruments[id]) && instruments[id].measured === true);
}

/** Percentage with one decimal; null when there is nothing to divide by. */
export function percent(value: Counts | null | undefined): number | null {
  return value ? Math.round((1000 * value.covered) / value.total) / 10 : null;
}

/** The artifact's JSON as a report; a malformed artifact is null, never a crash. */
export function parseCoverageReport(content: string): CoverageReport | null {
  let raw: unknown;
  try {
    raw = JSON.parse(content);
  } catch {
    return null;
  }
  if (!isRecord(raw) || !Array.isArray(raw.modules)) return null;
  const findings = Array.isArray(raw.findings) ? raw.findings.filter(isRecord) : [];
  const countOf = (path: string, kind: string) => findings.filter((f) => f.module === path && f.kind === kind).length;
  const complexity = ran(raw.instruments, "complexity-ts", "complexity-java");
  const debted = isRecord(raw.instruments) && Object.keys(raw.instruments).length > 0;
  const modules = raw.modules.filter(isRecord).flatMap((m): ModuleRow[] => {
    if (typeof m.path !== "string") return [];
    const measured = m.measured === true;
    return [
      {
        path: m.path,
        language: typeof m.language === "string" ? m.language : "",
        measured,
        reused: m.reused === true,
        reason: typeof m.reason === "string" ? m.reason : null,
        lines: measured ? counts(m.lines) : null,
        branches: measured ? counts(m.branches) : null,
        e2e: isRecord(m.e2e) ? counts(m.e2e.lines) : null,
        combined: isRecord(m.combined) ? counts(m.combined.lines) : null,
        combinedSource: m.combinedSource === "both" || m.combinedSource === "unit" || m.combinedSource === "e2e" ? m.combinedSource : null,
        ratchet: countOf(m.path, "ratchet"),
        deadExports: countOf(m.path, "dead-export"),
        mutation: mutationOf(m.mutation),
        mutationReason: isRecord(m.mutation) && typeof m.mutation.reason === "string" ? m.mutation.reason : null,
        duplication: duplicationOf(m.duplication),
        complexFunctions: complexity ? countOf(m.path, "complex-function") : null,
        debtMinutes: debted ? findings.filter((f) => f.module === m.path).reduce((n, f) => n + num(f.debtMinutes), 0) : null,
        quality: findings.filter((f) => f.module === m.path).flatMap(qualityOf),
      },
    ];
  });
  const truncated = isRecord(raw.truncated) ? Object.values(raw.truncated).reduce<number>((n, v) => n + num(v), 0) : 0;
  return { modules, redSuites: typeof raw.redSuites === "number" ? raw.redSuites : 0, truncated };
}

const sum = (rows: Counts[], key: keyof Counts) => rows.reduce((n, c) => n + c[key], 0);

function overall(rows: Counts[]): number | null {
  const total = sum(rows, "total");
  return total === 0 ? null : percent({ covered: sum(rows, "covered"), total });
}

/** The sum of a figure over the modules that have one; none having it is null, never 0. */
function total(values: (number | null)[]): number | null {
  const have = values.filter((v): v is number => v !== null);
  return have.length === 0 ? null : have.reduce((n, v) => n + v, 0);
}

/** Duplicated share of the lines jscpd scanned, over the modules that carry the figure. */
function duplicated(modules: ModuleRow[]): number | null {
  const rows = modules.flatMap((m) => (m.duplication ? [m.duplication] : []));
  const lines = rows.reduce((n, d) => n + d.totalLines, 0);
  return lines === 0 ? null : Math.round((1000 * rows.reduce((n, d) => n + d.duplicatedLines, 0)) / lines) / 10;
}

/** The tiles: coverage over the measured modules only, and the health counts over all of them. Nothing measured is null. */
export function figuresOf(report: CoverageReport): Figures {
  const measured = report.modules.filter((m) => m.measured);
  const has = report.modules.length > 0;
  return {
    line: overall(measured.flatMap((m) => (m.lines ? [m.lines] : []))),
    branch: overall(measured.flatMap((m) => (m.branches ? [m.branches] : []))),
    ratchet: has ? report.modules.reduce((n, m) => n + m.ratchet, 0) : null,
    deadExports: has ? report.modules.reduce((n, m) => n + m.deadExports, 0) : null,
    duplication: duplicated(report.modules),
    complexFunctions: total(report.modules.map((m) => m.complexFunctions)),
    debtMinutes: total(report.modules.map((m) => m.debtMinutes)),
  };
}

/** A module's line coverage by path, for the system map's inspector; null when the report did not measure it. */
export function lineCoverageOf(report: CoverageReport | null, path: string | undefined): number | null {
  const row = report?.modules.find((m) => m.path === path);
  return row?.measured ? percent(row.lines) : null;
}
