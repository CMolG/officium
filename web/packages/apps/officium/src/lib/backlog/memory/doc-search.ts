import type { DocSearchFilters, DocSearchResult } from "../types";
import type { DocAnswer, DocAnswerAccess } from "../doc-answer-repository";
import { isVisibleDoc, summaryOf } from "../../docs/doc-lifecycle";
import { matchDoc, snippetParts, updatedAfterOf } from "../../docs/doc-search-query";
import { ApiError } from "../api-error";
import { YOU } from "../memory-seed";
import { BUILTIN_DOCS } from "./sample-record";
import { MemoryDocFiles } from "./doc-files";

const SNIPPETS = 25;

/** How the demo's answers behave (JAVA-812): `off` is the flag off, the others the refusals the API gives. */
export type DocAnswerMode = "on" | "off" | "free" | "quota" | "down";
const REFUSALS: Record<"free" | "quota" | "down", ApiError> = {
  free: new ApiError("plan_required", "AI answers are part of the Personal plan", 403),
  quota: new ApiError("quota_reached", "You used this month's 200 answers; the count resets on 2026-12-01", 429),
  down: new ApiError("ai_unavailable", "The answer service is not reachable right now. Try again", 503),
};
const wordsOf = (text: string): string[] => text.toLowerCase().match(/[a-z0-9]{4,}/g) ?? [];

/** The API's ranked search (JAVA-800) over the in-memory pages: `lib/docs/doc-search-query.ts` holds the rules. */
export class MemoryDocSearch extends MemoryDocFiles {
  private docAnswerMode: DocAnswerMode = "on";
  private answerSeq = 0;
  readonly docAnswerVotes = new Map<string, boolean>();

  setDocAnswerMode(mode: DocAnswerMode): void {
    this.docAnswerMode = mode;
  }

  async docAnswersEnabled(): Promise<DocAnswerAccess> {
    return this.docAnswerMode === "off" ? "off" : this.docAnswerMode === "free" ? "plan" : "on";
  }

  /** Published pages only (never a draft, an archived page or a template), cited from the pages sent. */
  async askDocAnswer(projectId: string, question: string): Promise<DocAnswer> {
    if (this.docAnswerMode === "off") throw new ApiError("not_found", "Not found", 404);
    if (this.docAnswerMode !== "on") throw REFUSALS[this.docAnswerMode];
    const words = wordsOf(question);
    const sources = [...this.requireRecord(projectId).docs.values()]
      .filter((doc) => doc.publishedAt && !doc.archivedAt && !doc.template && isVisibleDoc(doc, YOU.accountId))
      .filter((doc) => wordsOf(`${doc.title} ${doc.body}`).some((word) => words.includes(word)))
      .slice(0, 6);
    if (!sources.length) return { id: `answer-${++this.answerSeq}`, answer: "", citations: [], noAnswer: true };
    const lead = sources[0].body.split("\n").find((line) => line.trim() && !line.startsWith("#")) ?? sources[0].title;
    return {
      id: `answer-${++this.answerSeq}`,
      answer: lead.trim(),
      citations: sources.map((doc) => ({ path: doc.path, title: doc.title })),
      noAnswer: false,
    };
  }

  async voteDocAnswer(_projectId: string, answerId: string, helpful: boolean): Promise<void> {
    this.docAnswerVotes.set(answerId, helpful);
  }

  async searchDocs(
    projectId: string,
    filters: DocSearchFilters,
    page: { offset?: number; limit?: number; signal?: AbortSignal } = {},
  ): Promise<DocSearchResult[]> {
    const text = filters.q.trim();
    if (!text) throw new ApiError("text_required", "Say what to search the pages for", 400);
    const after = updatedAfterOf(filters.updated, Date.now());
    // A template is never a search result (JAVA-801): Templates lists it.
    const own = [...this.requireRecord(projectId).docs.values()].filter((doc) => !doc.template && isVisibleDoc(doc, YOU.accountId));
    const builtin = filters.state && filters.state !== "published" ? [] : BUILTIN_DOCS.map((doc) => ({ ...doc, projectId }));
    const found = [...own, ...builtin]
      .filter((doc) => (filters.state === "archived" ? doc.archivedAt : filters.state === "unpublished" ? !doc.archivedAt && !doc.publishedAt : !doc.archivedAt))
      .filter((doc) => filters.state !== "published" || doc.publishedAt)
      .filter((doc) => !filters.collection || doc.path === filters.collection || doc.path.startsWith(`${filters.collection}/`))
      .filter((doc) => !filters.author || doc.createdBy.accountId === filters.author || doc.updatedBy.accountId === filters.author)
      .filter((doc) => !after || doc.updatedAt >= after)
      .flatMap((doc) => {
        const match = matchDoc(text, doc);
        return match ? [{ doc, match }] : [];
      })
      .sort((a, b) => Number(b.match.fullText) - Number(a.match.fullText) || Number(b.match.head) - Number(a.match.head) || a.doc.path.localeCompare(b.doc.path));
    const offset = page.offset ?? 0;
    const window = found.slice(offset, page.limit ? offset + page.limit : undefined);
    return window.map(({ doc }, index) => ({ ...summaryOf(doc), snippet: index < SNIPPETS ? snippetParts(text, doc.body) : [] }));
  }
}
