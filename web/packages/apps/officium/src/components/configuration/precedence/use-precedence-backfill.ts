"use client";

import { useCallback, useEffect, useState } from "react";

import { ApiError } from "../../../lib/backlog/api-error";
import { isConflict } from "../../../lib/backlog/types";
import { messageOf } from "../../../lib/configuration/project-api";
import { applyBackfill, previewBackfill, type BackfillApplied, type BackfillPreview } from "../../../lib/configuration/precedence-backfill";

export type BackfillPhase = "loading" | "error" | "ready" | "applying" | "applied" | "noSprint";

const NO_SPRINT = "precedence_no_active_sprint";

/**
 * One rule's backfill (JAVA-1819): the preview loads on mount, one apply goes out under the preview's version, and the
 * states are named. The two 409s are told apart by their code: a stale version reloads the preview and says so; no
 * active sprint has nothing to confirm.
 */
export function usePrecedenceBackfill(projectId: string, ruleId: string) {
  const [phase, setPhase] = useState<BackfillPhase>("loading");
  const [preview, setPreview] = useState<BackfillPreview | null>(null);
  const [applied, setApplied] = useState<BackfillApplied | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    previewBackfill(projectId, ruleId).then(
      (value) => {
        if (cancelled) return;
        setPreview(value);
        setPhase("ready");
      },
      (err: unknown) => {
        if (cancelled) return;
        if (err instanceof ApiError && err.code === NO_SPRINT) return setPhase("noSprint");
        setError(messageOf(err));
        setPhase("error");
      },
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, ruleId, attempt]);

  const reload = useCallback(() => {
    setPhase("loading");
    setError(null);
    setAttempt((n) => n + 1);
  }, []);

  async function apply() {
    if (!preview || phase !== "ready") return;
    setPhase("applying");
    setError(null);
    setConflict(false);
    try {
      const result = await applyBackfill(projectId, ruleId, preview.version);
      if (isConflict(result)) {
        setConflict(true);
        reload();
      } else {
        setApplied(result);
        setPhase("applied");
      }
    } catch (err) {
      if (err instanceof ApiError && err.code === NO_SPRINT) return setPhase("noSprint");
      setError(messageOf(err));
      setPhase("ready");
    }
  }

  return { phase, preview, applied, error, conflict, apply, retry: reload };
}
