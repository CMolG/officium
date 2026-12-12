import type { Actor } from "./types";

/** One use of a capability on a card (JAVA-1839). Officium runs nothing: an agent or a member reports it. */
export interface CapabilityExecution {
  id: string;
  /** The card key, for example OFF-101. */
  card: string;
  capability: string;
  version: number;
  approach: string;
  phase: string;
  role: string;
  ranBy: Actor;
  /** An https link to what it left; shown as text and opened only by the member it names. */
  artifactUrl: string | null;
  /** The member who can open the artifact: id and name, never an email. */
  canOpen: { accountId: string; name: string } | null;
  status: "running" | "succeeded" | "failed" | "cancelled";
  cost: number | null;
  costUnit: string | null;
  durationMs: number | null;
  createdAt: string;
}
