"use client";

import { useState } from "react";
import { Text } from "@javadaba/ui";

import type { NodeMeta } from "../../lib/system-design/graph-artifact";
import { toFlow, type FlowMarks } from "../../lib/system-design/to-flow";
import type { SystemModel } from "../../lib/system-design/types";
import type { Finding } from "../../lib/systema/verdicts";
import { MapFlow } from "./MapFlow";
import { NodePanel } from "./NodePanel";

const NO_MARKS: FlowMarks = { nodes: new Map(), edges: new Set() };

/** What the snapshot adds to the hand-written model: per-node metadata, what changed and the findings. */
export type MapDetail = { meta: Record<string, NodeMeta>; changedNodes: Set<string>; findings: Finding[] };

export function MapStage({ model, marks = NO_MARKS, detail = null }: { model: SystemModel; marks?: FlowMarks; detail?: MapDetail | null }) {
  // The layout is in rem: measured when the box mounts, so the first paint is empty.
  const [rem, setRem] = useState<number | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const selected = model.nodes.find((n) => n.id === selectedId) ?? null;
  const flow = rem === null ? null : toFlow(model, rem, selectedId, marks);
  const label = `System map, ${model.nodes.length} nodes and ${model.edges.length} connections. Arrow keys move, plus and minus zoom, 0 fits.`;

  return (
    <div className="flex min-h-0 flex-1 flex-col md:flex-row">
      <div ref={(el) => {
          if (el && rem === null) setRem(parseFloat(getComputedStyle(el).fontSize) || 16);
        }} className="relative min-h-96 min-w-0 flex-1 overflow-hidden border-y border-[color:var(--jd-line)] md:border-y-0 md:border-r">
        {flow && <MapFlow nodes={flow.nodes} edges={flow.edges} label={label} onSelect={(id) => setSelectedId(id === selectedId ? null : id)} />}
        <Text className="pointer-events-none absolute bottom-3 left-3 hidden max-w-[40%] text-xs text-[color:var(--jd-muted)] sm:block">Drag to move around. Ctrl or Cmd and scroll to zoom.</Text>
      </div>
      {selected && <NodePanel model={model} node={selected} detail={detail} onClose={() => setSelectedId(null)} />}
    </div>
  );
}
