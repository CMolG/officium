import type { Node, NodeProps } from "@xyflow/react";

import type { FlowGroupData } from "../../lib/system-design/to-flow";

/** A group box behind its nodes: a labelled dashed outline around what belongs together. */
export function FlowGroup({ data }: NodeProps<Node<FlowGroupData>>) {
  return (
    <div data-testid="map-group" className="pointer-events-none size-full rounded-[18px] border-[1.25px] border-dashed border-[color:var(--jd-ink)]/32">
      <span className="absolute left-3 top-1.5 max-w-full truncate pr-6 text-[10px] font-bold uppercase tracking-[0.14em] text-[color:var(--jd-ink)]/55">{data.label}</span>
    </div>
  );
}
