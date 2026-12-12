"use client";

import { useCallback, useEffect, useState } from "react";

import { ApiError } from "../backlog/api-error";
import type { DocAnswer, DocAnswerAccess } from "../backlog/doc-answer-repository";
import type { BacklogRepository } from "../backlog/repository";

export type AnswerState =
  | { phase: "idle" }
  | { phase: "asking"; question: string }
  | { phase: "answered"; question: string; answer: DocAnswer; vote: boolean | null }
  | { phase: "refused"; question: string; kind: "plan" | "quota" | "unavailable" | "other"; message: string };

const refusalKind = (err: unknown) =>
  !(err instanceof ApiError) ? "other" : err.code === "plan_required" ? "plan" : err.code === "quota_reached" ? "quota" : err.status === 503 || err.status === 0 ? "unavailable" : "other";

/**
 * Asking the documentation (JAVA-812). The question goes out ONLY from `ask` (the Ask action), never from typing,
 * and the control exists only while the flag is on: off, the probe is a 404 and `enabled` stays false.
 */
export function useDocAnswer(projectId: string, repository: BacklogRepository) {
  const [access, setAccess] = useState<DocAnswerAccess>("off");
  const [state, setState] = useState<AnswerState>({ phase: "idle" });

  useEffect(() => {
    let live = true;
    repository.docAnswersEnabled(projectId).then((value) => live && setAccess(value));
    return () => void (live = false);
  }, [projectId, repository]);

  const ask = useCallback(
    (question: string) => {
      setState({ phase: "asking", question });
      repository.askDocAnswer(projectId, question).then(
        (answer) => setState({ phase: "answered", question, answer, vote: null }),
        (err) =>
          setState({
            phase: "refused",
            question,
            kind: refusalKind(err),
            message: err instanceof Error ? err.message : "Couldn't get an answer.",
          }),
      );
    },
    [projectId, repository],
  );

  const vote = useCallback(
    (helpful: boolean) => {
      if (state.phase !== "answered") return;
      setState({ ...state, vote: helpful });
      repository.voteDocAnswer(projectId, state.answer.id, helpful).catch(() => setState({ ...state, vote: null }));
    },
    [projectId, repository, state],
  );

  const dismiss = useCallback(() => setState({ phase: "idle" }), []);
  return { access, enabled: access === "on", state, ask, vote, dismiss };
}
