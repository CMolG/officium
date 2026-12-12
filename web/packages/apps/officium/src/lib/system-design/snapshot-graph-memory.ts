import { parseGraphArtifact, type SystemGraph } from "./graph-artifact";

declare global {
  interface Window {
    /** A spec's own graphs by snapshot id; a null value is a snapshot with no graph artifact. */
    __OFFICIUM_GRAPHS__?: Record<string, string | null>;
  }
}

const BASE = {
  groups: [{ id: "packages", label: "Packages" }, { id: "api", label: "API contexts" }],
  nodes: [
    { id: "@javadaba/ui", label: "ui", kind: "service", group: "packages" },
    { id: "@javadaba/officium", label: "officium", kind: "app", group: "packages" },
    { id: "@javadaba/sdk", label: "sdk", kind: "service", group: "packages" },
    { id: "api:officium", label: "officium", kind: "service", group: "api" },
  ],
  edges: [
    { from: "@javadaba/officium", to: "@javadaba/ui" },
    { from: "@javadaba/officium", to: "@javadaba/sdk" },
    { from: "@javadaba/officium", to: "api:officium" },
  ],
  meta: {
    "@javadaba/ui": { path: "packages/ui", fanIn: 1, fanOut: 0, tree: "t-ui" },
    "@javadaba/officium": { path: "packages/apps/officium", fanIn: 0, fanOut: 3, tree: "t-off" },
    "@javadaba/sdk": { path: "packages/sdk", fanIn: 1, fanOut: 0, tree: "t-sdk" },
    "api:officium": { path: "javadaba-api/contexts/officium", fanIn: 1, fanOut: 0, tree: "t-api" },
  },
};

/** The sweep adds one dependency (ui to sdk) and edits the sdk directory. */
const SWEEP = {
  ...BASE,
  edges: [...BASE.edges, { from: "@javadaba/ui", to: "@javadaba/sdk" }],
  meta: { ...BASE.meta, "@javadaba/sdk": { ...BASE.meta["@javadaba/sdk"], tree: "t-sdk-2" } },
};

const DEMO: Record<string, string> = {
  "snap-sprint-5": JSON.stringify(BASE),
  "snap-sprint-5-tip": JSON.stringify(SWEEP),
  "snap-sprint-4": JSON.stringify(BASE),
};

/** The in-memory backend's graph for a snapshot: what a spec set, else the demo; unknown ids have none. */
export function memoryGraph(snapshotId: string): SystemGraph | null {
  const content = (window.__OFFICIUM_GRAPHS__ ?? DEMO)[snapshotId];
  return content ? parseGraphArtifact(content) : null;
}
