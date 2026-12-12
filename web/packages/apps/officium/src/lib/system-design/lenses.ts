import type { Finding } from "../systema/verdicts";
import type { SystemGraph } from "./graph-artifact";
import type { FlowMarks } from "./to-flow";

export const LENSES = ["none", "changed", "coverage", "findings"] as const;
export type Lens = (typeof LENSES)[number];

export const isLens = (value: string | null): value is Lens => LENSES.some((l) => l === value);

const edgeKey = (e: { from: string; to: string }) => `${e.from}>${e.to}`;

export interface Changes {
  /** Nodes that are new, or whose directory's tree hash differs from the baseline's. */
  nodes: Set<string>;
  /** `from>to` keys of the edges the baseline does not have. */
  edges: Set<string>;
}

/** Changed in the branch versus its baseline: a new node, a new edge, or a node whose tree hash moved. */
export function changed(base: SystemGraph, head: SystemGraph): Changes {
  const known = new Set(base.model.nodes.map((n) => n.id));
  const nodes = new Set<string>();
  const edges = new Set<string>();
  const baseEdges = new Set(base.model.edges.map(edgeKey));
  for (const e of head.model.edges) {
    if (baseEdges.has(edgeKey(e))) continue;
    edges.add(edgeKey(e));
    // A dependency added between two packages changes both of them.
    nodes.add(e.from);
    nodes.add(e.to);
  }
  for (const n of head.model.nodes) {
    const before = base.meta[n.id]?.tree;
    const now = head.meta[n.id]?.tree;
    if (!known.has(n.id) || (before && now && before !== now)) nodes.add(n.id);
  }
  return { nodes, edges };
}

export const edgeChanged = (changes: Changes, e: { from: string; to: string }) => changes.edges.has(edgeKey(e));

export type CoverageReading = { state: "not-measured" } | { state: "measured"; line: number };

/** Coverage of a node. Nothing measures it until the Coverage card ships its artifact: never a guess. */
export function coverage(coverageByNode: Record<string, number> | null, nodeId: string): CoverageReading {
  const line = coverageByNode?.[nodeId];
  return line === undefined ? { state: "not-measured" } : { state: "measured", line };
}

/** The findings under a node's path (a finding with no path belongs to no node). */
export function findingsOf(path: string | undefined, findings: Finding[]): Finding[] {
  if (!path) return [];
  return findings.filter((f) => f.path !== null && (f.path === path || f.path.startsWith(`${path}/`)));
}

/** What a lens writes on the cards: a mark and a note in words, so no lens speaks by color alone. */
export function marksFor(lens: Lens, head: SystemGraph, base: SystemGraph | null, findings: Finding[], coverageByNode: Record<string, number> | null = null): FlowMarks {
  const marks: FlowMarks = { nodes: new Map(), edges: new Set() };
  if (lens === "changed" && base) {
    const c = changed(base, head);
    c.nodes.forEach((id) => marks.nodes.set(id, { mark: "changed", note: "Changed" }));
    c.edges.forEach((k) => marks.edges.add(k));
  }
  for (const n of head.model.nodes) {
    if (lens === "findings") {
      const count = findingsOf(head.meta[n.id]?.path, findings).length;
      if (count > 0) marks.nodes.set(n.id, { mark: "finding", note: `${count} finding${count === 1 ? "" : "s"}` });
    }
    if (lens === "coverage") {
      const c = coverage(coverageByNode, n.id);
      marks.nodes.set(n.id, { mark: null, note: c.state === "measured" ? `Coverage ${c.line}%` :"Coverage not measured" });
    }
  }
  return marks;
}
