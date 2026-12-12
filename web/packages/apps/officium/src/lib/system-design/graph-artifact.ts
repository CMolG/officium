import { parseSystemDesign } from "./parse";
import type { SystemModel } from "./types";

/** What the collector records beside the map's shape for each node (`meta`, keyed by node id). */
export interface NodeMeta {
  path: string;
  fanIn: number;
  fanOut: number;
  /** Git tree hash of the node's directory; a node whose hash differs between two snapshots changed. */
  tree: string | null;
}

export interface SystemGraph {
  model: SystemModel;
  meta: Record<string, NodeMeta>;
}

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null && !Array.isArray(value);

/**
 * The snapshot's `graph` artifact (the Systema skill's collector) as the map's model plus per-node metadata.
 * The shape is the hand-written page's, so one parser validates both; a malformed artifact is null, never a crash.
 */
export function parseGraphArtifact(content: string): SystemGraph | null {
  let raw: unknown;
  try {
    raw = JSON.parse(content);
  } catch {
    return null;
  }
  if (!isRecord(raw)) return null;
  const parsed = parseSystemDesign("```system-design\n" + JSON.stringify(raw) + "\n```");
  if (!parsed.ok) return null;
  const meta: Record<string, NodeMeta> = {};
  if (isRecord(raw.meta)) {
    for (const [id, m] of Object.entries(raw.meta)) {
      if (!isRecord(m) || typeof m.path !== "string") continue;
      meta[id] = { path: m.path, fanIn: Number(m.fanIn) || 0, fanOut: Number(m.fanOut) || 0, tree: typeof m.tree === "string" ? m.tree : null };
    }
  }
  return { model: parsed.model, meta };
}
