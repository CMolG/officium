import { Handle, Position, type NodeProps, type Node } from "@xyflow/react";
import { Text } from "@javadaba/ui";

import type { FlowNodeData } from "../../lib/system-design/to-flow";
import { KindChip } from "./KindChip";
import { KINDS } from "./kinds";

const HIDDEN_HANDLE = { opacity: 0, pointerEvents: "none" } as const;
const MARK_RING = { changed: "border-[color:var(--jd-warn)]", finding: "border-[color:var(--jd-bad)]" } as const;

/**
 * One node as a card, drawn as Doc-Systema draws it: white, a hairline, the kind's tinted chip and the name and kind in
 * words. A button inside xyflow's node wrapper: a click bubbles to `onNodeClick`, and Enter or Space on it is a click.
 * A lens adds a note in words, and a ring, so it never speaks by color alone.
 */
export function FlowNode({ id, data }: NodeProps<Node<FlowNodeData>>) {
  const { word } = KINDS[data.kind];
  const ring = data.mark ? MARK_RING[data.mark] : "border-[color:var(--jd-ink)]/28";
  return (
    <>
      <Handle type="target" position={Position.Left} isConnectable={false} style={HIDDEN_HANDLE} />
      <button
        type="button"
        data-map-node
        data-testid="map-node"
        data-node-id={id}
        data-mark={data.mark ?? undefined}
        aria-pressed={data.selected}
        className={`flex size-full flex-row items-center gap-3 rounded-[12px] border-[1.25px] bg-[color:var(--jd-raised)] px-3 text-left transition-colors hover:border-[color:var(--jd-ink)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[color:var(--jd-ink)] ${
          data.selected ? "border-[2.5px] border-[color:var(--jd-ink)] outline-1 outline-dashed outline-offset-[5px] outline-[color:var(--jd-ink)]/50" : ring
        } ${data.mark ? "border-[2.5px]" : ""}`}
      >
        <KindChip kind={data.kind} />
        <span className="flex min-w-0 flex-1 flex-col">
          <Text className="line-clamp-2 text-[13px] font-bold leading-tight text-[color:var(--jd-ink)]">{data.label}</Text>
          <Text className="text-[10.5px] font-medium text-[color:var(--jd-muted)]">{word}</Text>
          {data.note && (
            <Text data-testid="map-node-note" className="truncate text-[10.5px] font-bold text-[color:var(--jd-ink)]">
              {data.note}
            </Text>
          )}
        </span>
      </button>
      <Handle type="source" position={Position.Right} isConnectable={false} style={HIDDEN_HANDLE} />
    </>
  );
}
