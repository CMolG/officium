import type { Edge, Node } from "@xyflow/react";

import { NODE_H, NODE_W, layoutSystem, type SystemLayout } from "./layout";
import type { NodeKind, SystemModel } from "./types";

export type Mark = "changed" | "finding" | null;
export type FlowNodeData = { label: string; kind: NodeKind; selected: boolean; mark: Mark; note: string | null; [key: string]: unknown };
export type FlowGroupData = { label: string; [key: string]: unknown };

export interface FlowMarks {
  nodes: Map<string, { mark: Mark; note?: string }>;
  edges: Set<string>;
}

const NO_MARKS: FlowMarks = { nodes: new Map(), edges: new Set() };

/**
 * `layoutSystem`'s output as xyflow nodes and edges (pure). Groups are group nodes and their cards are their children,
 * positioned relative to the group, which is what xyflow needs for a parent. Back edges (cycles) are dashed.
 */
export function toFlow(model: SystemModel, rem: number, selectedId: string | null, marks: FlowMarks = NO_MARKS, layout: SystemLayout = layoutSystem(model, rem)) {
  const groupAt = new Map(layout.groups.map((g) => [g.id, g]));
  const groups: Node<FlowGroupData>[] = layout.groups.map((g) => ({
    id: `group:${g.id}`,
    type: "group",
    position: { x: g.x, y: g.y },
    data: { label: g.label },
    style: { width: g.width, height: g.height },
    draggable: false,
    selectable: false,
    zIndex: 0,
  }));
  const nodes: Node<FlowNodeData>[] = layout.nodes.map((p) => {
    const group = p.node.group ? groupAt.get(p.node.group) : undefined;
    const mark = marks.nodes.get(p.node.id);
    return {
      id: p.node.id,
      type: "system",
      position: group ? { x: p.x - group.x, y: p.y - group.y } : { x: p.x, y: p.y },
      parentId: group ? `group:${group.id}` : undefined,
      data: { label: p.node.label, kind: p.node.kind, selected: p.node.id === selectedId, mark: mark?.mark ?? null, note: mark?.note ?? null },
      width: NODE_W * rem,
      height: NODE_H * rem,
      draggable: false,
      connectable: false,
      zIndex: 1,
    };
  });
  const edges: Edge[] = layout.edges.map((e) => {
    const hot = marks.edges.has(`${e.from}>${e.to}`);
    const touches = selectedId !== null && (e.from === selectedId || e.to === selectedId);
    return {
      id: e.key,
      source: e.from,
      target: e.to,
      label: e.label,
      type: "default",
      animated: false,
      selectable: false,
      className: [e.back ? "system-edge-back" : "", hot ? "system-edge-changed" : "", touches ? "system-edge-active" : ""].filter(Boolean).join(" "),
      style: { strokeDasharray: e.back ? "6 4" : undefined },
    };
  });
  return { nodes: [...groups, ...nodes], edges };
}
