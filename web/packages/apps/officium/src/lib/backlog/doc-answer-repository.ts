/** An AI answer over the published pages (JAVA-812, officium-api.md): the cited pages are always among those sent. */
export interface DocAnswer {
  id: string;
  answer: string;
  citations: { path: string; title: string }[];
  /** The pages do not say: shown as "No answer in this project's pages", never counted against the cap. */
  noAnswer: boolean;
}

/** `on`: Ask works; `plan`: the owner is on Free (answers are part of Personal); `off`: flag off, no control. */
export type DocAnswerAccess = "on" | "plan" | "off";

/** Asking the documentation (JAVA-812). Split from `BacklogRepository` so that file keeps its architecture ceiling. */
export interface DocAnswerRepository {
  /** Whether `officium.docs.ai-answers.enabled` is on: off, the endpoint answers 404 and the Ask control is absent. */
  docAnswersEnabled(projectId: string): Promise<DocAnswerAccess>;
  /** Asked only by the Ask action, never on typing. 403 `plan_required`, 429 `quota_reached` (reset date in the message), 503 `ai_unavailable`. */
  askDocAnswer(projectId: string, question: string): Promise<DocAnswer>;
  voteDocAnswer(projectId: string, answerId: string, helpful: boolean): Promise<void>;
}
