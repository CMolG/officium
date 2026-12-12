import { memoryDeleteTerm, memoryGlossary, memorySetChecker, memoryUpsertTerms } from "./memory-glossary";
import { MEMORY_BACKEND, projectRequest } from "./project-api";

/**
 * `GET /projects/{id}/glossary`, `PUT .../glossary/terms`, `DELETE .../glossary/terms/{canonical}` and
 * `PUT /projects/{id}/quality-settings` (JAVA-1830): the project's term store and its writing checker switch.
 * One name per concept: a term lists the words it replaces, and the checker warns when saved text uses one of them.
 */
export interface GlossaryTerm {
  canonical: string;
  kind: string | null;
  category: string | null;
  synonyms: string[];
  note: string | null;
  version: number;
}

export interface Glossary {
  terms: GlossaryTerm[];
  writingChecker: boolean;
}

/** What a save sends for one term; `expectedVersion` is the version the tab read, so a stale write is refused. */
export interface TermDraft {
  canonical: string;
  kind: string | null;
  category: string | null;
  synonyms: string[];
  note: string | null;
  expectedVersion: number | null;
}

export async function getGlossary(projectId: string): Promise<Glossary> {
  if (MEMORY_BACKEND) return memoryGlossary(projectId);
  return projectRequest<Glossary>(`/projects/${projectId}/glossary`);
}

export async function upsertTerms(projectId: string, terms: TermDraft[]): Promise<void> {
  if (MEMORY_BACKEND) return memoryUpsertTerms(projectId, terms);
  await projectRequest(`/projects/${projectId}/glossary/terms`, { method: "PUT", body: JSON.stringify({ terms }) });
}

export async function deleteTerm(projectId: string, canonical: string): Promise<void> {
  if (MEMORY_BACKEND) return memoryDeleteTerm(projectId, canonical);
  await projectRequest(`/projects/${projectId}/glossary/terms/${encodeURIComponent(canonical)}`, { method: "DELETE" });
}

export async function setWritingChecker(projectId: string, enabled: boolean): Promise<void> {
  if (MEMORY_BACKEND) return memorySetChecker(projectId, enabled);
  await projectRequest(`/projects/${projectId}/quality-settings`, { method: "PUT", body: JSON.stringify({ writing: { enabled } }) });
}
