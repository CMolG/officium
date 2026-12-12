import type { DocStorageFigures } from "./doc-types";
import type { Actor } from "./types";

/** The project's documentation settings (JAVA-794). Only the owner changes them. */
export interface DocSettings {
  historyDays: number;
  version: number;
  updatedBy: Actor | null;
  updatedAt: string | null;
  storage: DocStorageFigures;
  /** The colour profile of the automatic icons: "western" or "chinese" (JAVA-1767). */
  iconCulture: "western" | "chinese";
  /** "refuse" turns away an agent's page whose frontmatter is wrong; "warn" saves it with warnings (JAVA-2244). */
  agentFrontmatter: "warn" | "refuse";
  /** The tags agents may use; empty declares none (JAVA-2244). */
  tagVocabulary: string[];
}

/** What `updateDocSettings` takes: any field, left out keeps its value. */
export interface DocSettingsInput {
  historyDays?: number;
  iconCulture?: string;
  agentFrontmatter?: string;
  tagVocabulary?: string[];
  expectedVersion?: number;
}
