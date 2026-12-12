"use client";

import { useRef, type KeyboardEvent } from "react";
import { Background, BackgroundVariant, MiniMap, Panel, ReactFlow, useReactFlow, type Edge, type Node } from "@xyflow/react";
import "@xyflow/react/dist/base.css";
import { Maximize2, Minus, Plus } from "lucide-react";
import { Button } from "@javadaba/ui";

import { FlowGroup } from "./FlowGroup";
import { FlowNode } from "./FlowNode";

const NODE_TYPES = { system: FlowNode, group: FlowGroup };
const ZOOM_BUTTON = "size-11 bg-[color:var(--jd-raised)]";
const KEY_STEP = 48;
const PHONE_WIDTH = 640;
/** A phone fits no lower than 0.7, so labels stay readable and the user pans; a laptop fits the whole graph. */
const fitFor = (width: number) => ({ padding: 0.08, minZoom: width > 0 && width < PHONE_WIDTH ? 0.7 : 0.3, maxZoom: 1 });

/** Arrows pan, plus and minus zoom, 0 fits: what a map you only look at needs, on top of xyflow's drag and wheel. */
function useMapKeys(fit: () => object) {
  const flow = useReactFlow();
  return (e: KeyboardEvent) => {
    const pan = { ArrowLeft: [KEY_STEP, 0], ArrowRight: [-KEY_STEP, 0], ArrowUp: [0, KEY_STEP], ArrowDown: [0, -KEY_STEP] }[e.key];
    if (pan) {
      const v = flow.getViewport();
      void flow.setViewport({ ...v, x: v.x + pan[0], y: v.y + pan[1] });
    } else if (e.key === "+" || e.key === "=") void flow.zoomIn();
    else if (e.key === "-") void flow.zoomOut();
    else if (e.key === "0") void flow.fitView(fit());
    else return;
    e.preventDefault();
  };
}

export function MapFlowInner({ nodes, edges, label, onSelect }: { nodes: Node[]; edges: Edge[]; label: string; onSelect: (id: string | null) => void }) {
  const flow = useReactFlow();
  const box = useRef<HTMLDivElement>(null);
  const fit = () => fitFor(box.current?.clientWidth ?? 0);
  const onKeyDown = useMapKeys(fit);
  return (
    <div ref={box} role="application" tabIndex={0} aria-label={label} data-testid="system-map" onKeyDown={onKeyDown} className="size-full outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[color:var(--jd-ink)]">
      <ReactFlow
        nodes={nodes}
        edges={edges}
        nodeTypes={NODE_TYPES}
        className="light"
        nodesDraggable={false}
        nodesConnectable={false}
        nodesFocusable={false}
        edgesFocusable={false}
        elementsSelectable
        panOnScroll
        minZoom={0.1}
        onInit={() => void flow.fitView(fit())}
        onNodeClick={(_, node) => node.type === "system" && onSelect(node.id)}
        onPaneClick={() => onSelect(null)}
      >
        <Background variant={BackgroundVariant.Dots} gap={22} size={1.2} color="color-mix(in srgb, var(--jd-ink) 14%, transparent)" />
        <MiniMap pannable zoomable aria-label="Map overview" maskColor="color-mix(in srgb, var(--jd-page) 70%, transparent)" className="!hidden sm:!block" />
        <Panel position="bottom-right" data-map-control className="!mb-3 !mr-3 flex flex-row gap-1.5 sm:!mb-40">
          <Button type="button" register="ui" variant="outline" size="icon" className={ZOOM_BUTTON} aria-label="Zoom out" onClick={() => void flow.zoomOut()}>
            <Minus size={16} aria-hidden="true" />
          </Button>
          <Button type="button" register="ui" variant="outline" size="icon" className={ZOOM_BUTTON} aria-label="Zoom in" onClick={() => void flow.zoomIn()}>
            <Plus size={16} aria-hidden="true" />
          </Button>
          <Button type="button" register="ui" variant="outline" size="icon" className={ZOOM_BUTTON} aria-label="Fit the map" onClick={() => void flow.fitView(fit())}>
            <Maximize2 size={16} aria-hidden="true" />
          </Button>
        </Panel>
      </ReactFlow>
    </div>
  );
}

