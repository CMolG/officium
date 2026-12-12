import { USES_MEMORY_BACKEND } from "../backlog/get-repository";
import { chooseSnapshots } from "../system-design/snapshot-graph";
import { get, type ControlBranch, type SnapshotView } from "./control-branches";
import { memoryStatistics } from "./statistics-memory";

/**
 * Systema > Statistics > [domain] (JAVA-1605): one domain's score read back from a snapshot, with what it rests on. A
 * sub-metric nobody measured stays null and says so; nothing here turns it into a 0.
 */

/** The domains that have a statistics page; each later domain is one more entry and reuses the view. */
export const STATISTICS_DOMAINS = ["architecture"] as const;
export type StatisticsDomain = (typeof STATISTICS_DOMAINS)[number];

export type SubMetricRow = { id: string; value: number | null; source: string | null; evidence: string | null };
export type ModifierRow = { id: string; flat: number; mult: number };
/** A highlight or insight: `id` is what makes a card made from it idempotent. */
export type InsightRow = { id: string; title: string; path: string | null; evidence: string | null };
export type DomainStatistics = {
  domain: string;
  score: number | null;
  subMetrics: SubMetricRow[];
  modifiers: ModifierRow[];
  highlights: InsightRow[];
  insights: InsightRow[];
};

/** The row of a domain as the API answers it: the lists arrive as JSON text. */
export type DomainResultRow = {
  domain: string;
  score: number | null;
  subMetricsJson?: string | null;
  modifiersJson?: string | null;
  highlightsJson?: string | null;
  insightsJson?: string | null;
};

const list = (json: string | null | undefined): unknown[] => {
  try {
    const value: unknown = json ? JSON.parse(json) : [];
    return Array.isArray(value) ? value : [];
  } catch {
    return [];
  }
};

const text = (v: unknown): string | null => (typeof v === "string" && v ? v : null);
const slug = (s: string) => s.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");

/** A plain string (an older snapshot) becomes an item whose id is its own slug. */
function insightOf(raw: unknown): InsightRow | null {
  if (typeof raw === "string") return { id: slug(raw), title: raw, path: null, evidence: null };
  const o = raw as Record<string, unknown> | null;
  const title = text(o?.title);
  return title ? { id: text(o?.id) ?? slug(title), title, path: text(o?.path), evidence: text(o?.evidence) } : null;
}

const present = <T,>(v: T | null): v is T => v !== null;

export function statisticsOf(row: DomainResultRow): DomainStatistics {
  return {
    domain: row.domain,
    score: row.score,
    subMetrics: list(row.subMetricsJson).map((m) => {
      const o = m as Record<string, unknown>;
      return { id: String(o.id), value: typeof o.value === "number" ? o.value : null, source: text(o.source), evidence: text(o.evidence) };
    }),
    modifiers: list(row.modifiersJson).map((m) => {
      const o = m as Record<string, unknown>;
      return { id: String(o.id), flat: Number(o.flat ?? 0), mult: Number(o.mult ?? 1) };
    }),
    highlights: list(row.highlightsJson).map(insightOf).filter(present),
    insights: list(row.insightsJson).map(insightOf).filter(present),
  };
}

/** What the view draws: the snapshot it read and the domain's statistics (null = that snapshot did not measure the domain). */
export type StatisticsAnswer = { snapshotId: string; statistics: DomainStatistics | null };

async function rowOf(projectId: string, snapshotId: string, domain: string): Promise<DomainResultRow | null> {
  if (USES_MEMORY_BACKEND) return memoryStatistics(snapshotId, domain);
  const view = await get<SnapshotView>(projectId, `/snapshots/${snapshotId}`);
  return (view.results as DomainResultRow[]).find((r) => r.domain === domain) ?? null;
}

/** The domain's statistics on the snapshot the map would draw (`?snapshot=` wins); null when there is no snapshot at all. */
export async function loadStatistics(
  projectId: string,
  branches: ControlBranch[],
  requested: string | null,
  domain: string,
): Promise<StatisticsAnswer | null> {
  const choice = chooseSnapshots(branches, requested);
  if (!choice) return null;
  const row = await rowOf(projectId, choice.headId, domain);
  return { snapshotId: choice.headId, statistics: row && row.score !== null ? statisticsOf(row) : null };
}
