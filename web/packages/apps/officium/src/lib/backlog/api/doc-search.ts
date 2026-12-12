import type { DocSearchFilters, DocSearchResult } from "../types";
import { ApiError } from "../api-error";
import type { DocAnswer, DocAnswerAccess } from "../doc-answer-repository";
import { updatedAfterOf } from "../../docs/doc-search-query";
import { ApiDocFiles } from "./doc-files";

/** Ranked full-text search of the documentation (JAVA-800, officium-api.md §8.7). */
export class ApiDocSearch extends ApiDocFiles {
  async searchDocs(
    projectId: string,
    filters: DocSearchFilters,
    page: { offset?: number; limit?: number; signal?: AbortSignal } = {},
  ): Promise<DocSearchResult[]> {
    const params = new URLSearchParams({ q: filters.q.trim() });
    const set = (key: string, value: string | number | undefined) => value !== undefined && value !== "" && params.set(key, String(value));
    set("collection", filters.collection);
    set("author", filters.author);
    set("updatedAfter", updatedAfterOf(filters.updated, Date.now()));
    set("state", filters.state);
    set("limit", page.limit);
    set("offset", page.offset);
    return this.request<DocSearchResult[]>(`/projects/${projectId}/docs?${params}`, { signal: page.signal });
  }

  /** JAVA-812: the flag off answers 404, which is "absent", not an error; any other failure leaves the control out too. */
  async docAnswersEnabled(projectId: string): Promise<DocAnswerAccess> {
    return this.request<void>(`/projects/${projectId}/docs/answers`).then(
      (): DocAnswerAccess => "on",
      (err): DocAnswerAccess => (err instanceof ApiError && err.code === "plan_required" ? "plan" : "off"),
    );
  }

  askDocAnswer(projectId: string, question: string): Promise<DocAnswer> {
    return this.request<DocAnswer>(`/projects/${projectId}/docs/answers`, { method: "POST", body: JSON.stringify({ question }) });
  }

  async voteDocAnswer(projectId: string, answerId: string, helpful: boolean): Promise<void> {
    await this.request<void>(`/projects/${projectId}/docs/answers/${answerId}/vote`, { method: "PUT", body: JSON.stringify({ helpful }) });
  }
}
