import { USES_MEMORY_BACKEND } from "../backlog/get-repository";
import { chooseSnapshots } from "../system-design/snapshot-graph";
import { get, type ControlBranch, type SnapshotView } from "./control-branches";
import { memoryCoverage } from "./coverage-memory";
import { parseCoverageReport, type CoverageReport } from "./coverage-report";
import type { Gate, Sweep } from "./verdicts";

/** What the Coverage view draws: the chosen snapshot's report (null = that snapshot measured none) and the gate of its sweep. */
export type CoverageAnswer = { snapshotId: string; report: CoverageReport | null; gate: Gate | null };

/** The branch whose sweep is the chosen snapshot, so its gate rides along; a baseline has none. */
function gateOf(branches: ControlBranch[], snapshotId: string): Gate | null {
  const sweep: Sweep | undefined = branches.find((b) => b.sweep?.sweepId === snapshotId)?.sweep;
  return sweep?.gate ?? null;
}

async function reportOf(projectId: string, snapshotId: string): Promise<CoverageReport | null> {
  if (USES_MEMORY_BACKEND) return memoryCoverage(snapshotId);
  const view = await get<SnapshotView>(projectId, `/snapshots/${snapshotId}`);
  const artifact = view.artifacts?.find((a) => a.kind === "coverage-report");
  return artifact ? parseCoverageReport(artifact.content) : null;
}

/** The coverage of the snapshot the map would draw (`?snapshot=` wins); null when there is no snapshot at all. */
export async function loadCoverage(projectId: string, branches: ControlBranch[], requested: string | null): Promise<CoverageAnswer | null> {
  const choice = chooseSnapshots(branches, requested);
  if (!choice) return null;
  return { snapshotId: choice.headId, report: await reportOf(projectId, choice.headId), gate: gateOf(branches, choice.headId) };
}
