import { apiFetch } from "@javadaba/sdk/platform";

import { USES_MEMORY_BACKEND } from "../backlog/get-repository";
import { memoryAnswer } from "./control-branches-memory";
import type { Sweep } from "./verdicts";

/**
 * Systema's control branches: each with the baseline snapshot taken where it forked from `main`. A baseline that was
 * never measured says so; nothing here turns a missing measurement into a number.
 */

export type DomainScore = { domain: string; score: number | null };

export type Baseline =
  | { state: "none" }
  | { state: "running"; snapshotId?: string }
  | { state: "failed"; reason: string | null; snapshotId?: string }
  | { state: "completed"; finishedAt: string | null; domains: DomainScore[]; snapshotId?: string };

export type ControlBranch = {
  name: string;
  baseRef: string;
  status: "OPEN" | "MERGED" | "ABANDONED";
  openedAt: string;
  baseline: Baseline;
  /** The sweep of the tip against its merge-base, when one was recorded. */
  sweep?: Sweep;
};

type BranchRow = Omit<ControlBranch, "baseline" | "sweep"> & { baseTree: string };
type SnapshotRow = { id: string; tree: string; status: "RUNNING" | "COMPLETED" | "FAILED"; failureReason: string | null; finishedAt: string | null };
export type SnapshotView = { snapshot: SnapshotRow; results: { domain: string; score: number | null }[]; artifacts?: { kind: string; content: string }[] };

/** The scores a baseline shows: only the domains that were measured. Empty means "not measured". */
export function measuredScores(baseline: Baseline): DomainScore[] {
  return baseline.state === "completed" ? baseline.domains.filter((d) => d.score !== null) : [];
}

/** The domains of the snapshot named by `?snapshot=`; none when it is not named or no branch has it. */
export function scoresOfSnapshot(branches: ControlBranch[], snapshotId: string | null): DomainScore[] {
  const hit = snapshotId ? branches.find((b) => snapshotIdOf(b) === snapshotId) : undefined;
  return hit?.baseline.state === "completed" ? hit.baseline.domains : [];
}

/** The snapshot of a branch's base tree: a completed one wins, then a running one, then the newest failure. */
export function snapshotOfTree(snapshots: SnapshotRow[], tree: string): SnapshotRow | null {
  const mine = snapshots.filter((s) => s.tree === tree);
  return mine.find((s) => s.status === "COMPLETED") ?? mine.find((s) => s.status === "RUNNING") ?? mine[0] ?? null;
}

/** The snapshot a branch's baseline is, when it has one. */
export function snapshotIdOf(branch: ControlBranch): string | null {
  return branch.baseline.state === "none" ? null : (branch.baseline.snapshotId ?? null);
}

export async function get<T>(projectId: string, path: string): Promise<T> {
  const res = await apiFetch(`/api/officium/v1/projects/${projectId}/systema${path}`);
  if (!res.ok) throw new Error(`Systema answered ${res.status}`);
  return (await res.json()) as T;
}

async function fromApi(projectId: string): Promise<ControlBranch[]> {
  const [branches, snapshots] = await Promise.all([get<BranchRow[]>(projectId, "/branches"), get<SnapshotRow[]>(projectId, "/snapshots?limit=200")]);
  return Promise.all(
    branches.map(async ({ baseTree, ...branch }): Promise<ControlBranch> => {
      const snapshot = snapshotOfTree(snapshots, baseTree);
      if (!snapshot) return { ...branch, baseline: { state: "none" } };
      if (snapshot.status === "RUNNING") return { ...branch, baseline: { state: "running", snapshotId: snapshot.id } };
      if (snapshot.status === "FAILED") return { ...branch, baseline: { state: "failed", reason: snapshot.failureReason, snapshotId: snapshot.id } };
      const view = await get<SnapshotView>(projectId, `/snapshots/${snapshot.id}`);
      return { ...branch, baseline: { state: "completed", finishedAt: snapshot.finishedAt, domains: view.results, snapshotId: snapshot.id } };
    }),
  );
}

export async function loadControlBranches(projectId: string): Promise<ControlBranch[]> {
  if (!USES_MEMORY_BACKEND) return fromApi(projectId);
  return memoryAnswer();
}
