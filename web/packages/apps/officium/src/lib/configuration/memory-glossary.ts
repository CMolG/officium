// The tab's twin of the term store and the writing checker switch (JAVA-1830), for the memory build (the demo and the
// e2e suite): one glossary per project, written in the server's order: owner check, then the synonym rule.
import { ApiError } from "../backlog/api-error";
import { getSharedBacklogRepository } from "../backlog/memory-repository";
import type { Glossary, GlossaryTerm, TermDraft } from "./glossary";

const stores = new Map<string, Glossary>();

export const memoryGlossary = (projectId: string): Glossary => stores.get(projectId) ?? { terms: [], writingChecker: false };

async function requireOwner(projectId: string) {
  const project = await getSharedBacklogRepository().getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can change the glossary", 403);
}

const clean = (synonyms: string[]) => synonyms.map((s) => s.trim()).filter(Boolean);

/** The server's rule: a word replaces one term only, and it is not another term's own name. */
function checkSynonyms(terms: GlossaryTerm[]) {
  const taken = new Map<string, string>();
  for (const term of terms) taken.set(term.canonical.toLowerCase(), term.canonical);
  for (const term of terms) {
    for (const word of term.synonyms.map((s) => s.toLowerCase())) {
      const owner = taken.get(word);
      if (owner && owner !== term.canonical) {
        throw new ApiError("term_synonym_taken", `"${word}" already belongs to the term "${owner}".`, 409);
      }
      taken.set(word, term.canonical);
    }
  }
}

export async function memoryUpsertTerms(projectId: string, drafts: TermDraft[]): Promise<void> {
  await requireOwner(projectId);
  const current = memoryGlossary(projectId);
  const next = new Map(current.terms.map((t) => [t.canonical, t]));
  for (const d of drafts) {
    const found = next.get(d.canonical);
    if (found && d.expectedVersion !== null && d.expectedVersion !== found.version) {
      throw new ApiError("version_conflict", `The term "${d.canonical}" changed since you read it.`, 409);
    }
    next.set(d.canonical, { canonical: d.canonical, kind: d.kind, category: d.category, synonyms: clean(d.synonyms), note: d.note?.trim() || null, version: (found?.version ?? 0) + 1 });
  }
  const terms = [...next.values()];
  checkSynonyms(terms);
  stores.set(projectId, { ...current, terms });
}

export async function memoryDeleteTerm(projectId: string, canonical: string): Promise<void> {
  await requireOwner(projectId);
  const current = memoryGlossary(projectId);
  stores.set(projectId, { ...current, terms: current.terms.filter((t) => t.canonical !== canonical) });
}

export async function memorySetChecker(projectId: string, enabled: boolean): Promise<void> {
  await requireOwner(projectId);
  stores.set(projectId, { ...memoryGlossary(projectId), writingChecker: enabled });
}

/** The test hook's lever: the terms the twin holds, replaced as another owner would have saved them. */
export function memoryGlossaryWrittenElsewhere(projectId: string, terms: GlossaryTerm[]): Glossary {
  const next = { ...memoryGlossary(projectId), terms };
  stores.set(projectId, next);
  return next;
}
