"use client";

import { useEffect, useState } from "react";

import type { SystemGraph } from "../../lib/system-design/graph-artifact";
import { chooseSnapshots, loadGraph } from "../../lib/system-design/snapshot-graph";
import { loadControlBranches } from "../../lib/systema/control-branches";
import { loadSweeps, type Finding } from "../../lib/systema/verdicts";

export type SnapshotGraphState =
  | { status: "loading" }
  | { status: "none" }
  | { status: "ready"; head: SystemGraph; base: SystemGraph | null; findings: Finding[] };

/**
 * The map the snapshot's collector drew, with the one it is compared against. "none" is any reason there is nothing to
 * draw (no snapshot, no graph artifact, the tracker not answering): the page then shows the hand-written map instead.
 */
export function useSnapshotGraph(projectId: string, requested: string | null): SnapshotGraphState {
  const [state, setState] = useState<SnapshotGraphState>({ status: "loading" });
  useEffect(() => {
    let cancelled = false;
    (async () => {
      const [branches, sweeps] = await Promise.all([loadControlBranches(projectId), loadSweeps(projectId)]);
      const swept = branches.map((b) => ({ ...b, sweep: sweeps[b.name] }));
      const choice = chooseSnapshots(swept, requested);
      const head = choice ? await loadGraph(projectId, choice.headId) : null;
      if (!choice || !head) return { status: "none" } as const;
      const base = choice.baseId ? await loadGraph(projectId, choice.baseId) : null;
      const findings = swept.find((b) => b.sweep?.sweepId === choice.headId)?.sweep?.domains.flatMap((d) => d.newFindings) ?? [];
      return { status: "ready", head, base, findings } as const;
    })().then(
      (next) => !cancelled && setState(next),
      () => !cancelled && setState({ status: "none" }),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, requested]);
  return state;
}
