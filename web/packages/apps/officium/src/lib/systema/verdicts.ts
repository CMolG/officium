import { apiFetch } from "@javadaba/sdk/platform";

import { USES_MEMORY_BACKEND } from "../backlog/get-repository";
import { memoryHistory, memorySweeps } from "./verdicts-memory";

/**
 * What a sweep says about a control branch: its tip compared with the merge-base it was swept against. Advisory only:
 * "not measured" is its own verdict, never a regression and never a 0.
 */

export type Finding = { id: string; title: string; path: string | null; evidence: string | null };
export type DomainVerdict = {
  domain: string;
  verdict: "REGRESSED" | "IMPROVED" | "UNCHANGED" | "NOT_MEASURED";
  baselineScore: number | null;
  sweepScore: number | null;
  newFindings: Finding[];
};
export type GateCondition = { name: string; measured: boolean; passed: boolean; detail: string };
/** The advisory coverage gate of a sweep (JAVA-1604): PASSED only when every condition was measured and passed. */
export type Gate = { verdict: "PASSED" | "FAILED" | "NOT_MEASURED"; conditions: GateCondition[] };
export type Sweep = { sweepId: string; sweepBaseRef: string | null; openedBaseRef: string | null; baseMoved: boolean; domains: DomainVerdict[]; gate?: Gate | null };
export type HistoryEntry = { name: string; mergeCommit: string | null; mergedAt: string; sweepId: string; scores: { domain: string; score: number | null }[] };

type VerdictRow = { name: string; sweepId: string; sweepBaseRef: string | null; openedBaseRef: string | null; baseMoved: boolean; verdict: { domains: DomainVerdict[] }; gate?: Gate | null };

/** The domains that regressed: the only ones a branch's chip calls out. */
export function regressions(sweep: Sweep | undefined): DomainVerdict[] {
  return sweep?.domains.filter((d) => d.verdict === "REGRESSED") ?? [];
}

/** Where a domain's finding leads: the snapshot that measured it, at that domain. */
export function findingHref(base: string, sweepId: string, domain: string): string {
  return `${base}/statistics/${domain}?snapshot=${sweepId}`;
}

/** The sweeps by branch name. A tracker that cannot answer leaves every branch unswept, it never fails the page. */
export async function loadSweeps(projectId: string): Promise<Record<string, Sweep>> {
  if (USES_MEMORY_BACKEND) return memorySweeps();
  try {
    const res = await apiFetch(`/api/officium/v1/projects/${projectId}/systema/branches:verdicts`);
    if (!res.ok) return {};
    const rows = (await res.json()) as VerdictRow[];
    return Object.fromEntries(rows.map(({ name, verdict, ...rest }) => [name, { ...rest, domains: verdict.domains }]));
  } catch {
    return {};
  }
}

export async function loadHistory(projectId: string): Promise<HistoryEntry[]> {
  if (USES_MEMORY_BACKEND) {
    const answer = memoryHistory();
    if (answer === "error") throw new Error("Systema answered 500");
    return answer;
  }
  const res = await apiFetch(`/api/officium/v1/projects/${projectId}/systema/history`);
  if (!res.ok) throw new Error(`Systema answered ${res.status}`);
  return (await res.json()) as HistoryEntry[];
}

/** One line per domain: its measured scores over the merged branches, oldest first. Not measured is skipped, never 0. */
export function historySeries(entries: HistoryEntry[]): { domain: string; points: number[] }[] {
  const out = new Map<string, number[]>();
  [...entries]
    .sort((a, b) => a.mergedAt.localeCompare(b.mergedAt))
    .forEach((e) =>
      e.scores.forEach((s) => s.score !== null && out.set(s.domain, [...(out.get(s.domain) ?? []), s.score])),
    );
  return [...out].map(([domain, points]) => ({ domain, points }));
}
