"use client";

import { ReactFlowProvider, type Edge, type Node } from "@xyflow/react";

import { MapFlowInner } from "./MapFlowInner";

/** The map on xyflow: read only (nothing drags or connects), with pan, zoom, minimap and fit. */
export function MapFlow(props: { nodes: Node[]; edges: Edge[]; label: string; onSelect: (id: string | null) => void }) {
  return (
    <ReactFlowProvider>
      <MapFlowInner {...props} />
    </ReactFlowProvider>
  );
}
