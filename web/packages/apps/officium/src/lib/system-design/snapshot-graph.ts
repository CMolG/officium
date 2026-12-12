import { USES_MEMORY_BACKEND } from "../backlog/get-repository";
import { get, snapshotIdOf, type ControlBranch, type SnapshotView } from "../systema/control-branches";
import { parseGraphArtifact, type SystemGraph } from "./graph-artifact";
import { memoryGraph } from "./snapshot-graph-memory";

/** The snapshot the map draws (`headId`) and the one the change lens compares it with (`baseId`, when known). */
export type Choice = { headId: string; baseId: string | null };

/**
 * `?snapshot=` wins; else the open control branch's sweep, then its baseline; else the newest completed baseline.
 * A sweep is compared with the baseline it was swept against; a baseline has nothing to compare with.
 */
export function chooseSnapshots(branches: ControlBranch[], requested: string | null): Choice | null {
  const swept = (b: ControlBranch): Choice | null => (b.sweep ? { headId: b.sweep.sweepId, baseId: snapshotIdOf(b) } : null);
  const baseline = (b: ControlBranch): Choice | null => {
    const id = snapshotIdOf(b);
    return id && b.baseline.state === "completed" ? { headId: id, baseId: null } : null;
  };
  if (requested) {
    for (const b of branches) {
      const hit = swept(b);
      if (hit?.headId === requested) return hit;
    }
    return branches.some((b) => snapshotIdOf(b) === requested) ? { headId: requested, baseId: null } : null;
  }
  const open = branches.filter((b) => b.status === "OPEN");
  for (const b of open) {
    const hit = swept(b) ?? baseline(b);
    if (hit) return hit;
  }
  for (const b of branches) {
    const hit = baseline(b);
    if (hit) return hit;
  }
  return null;
}

/** A snapshot's graph artifact; null when it has none or it does not parse (the page then falls back to the hand-written map). */
export async function loadGraph(projectId: string, snapshotId: string): Promise<SystemGraph | null> {
  if (USES_MEMORY_BACKEND) return memoryGraph(snapshotId);
  const view = await get<SnapshotView>(projectId, `/snapshots/${snapshotId}`);
  const artifact = view.artifacts?.find((a) => a.kind === "graph");
  return artifact ? parseGraphArtifact(artifact.content) : null;
}
