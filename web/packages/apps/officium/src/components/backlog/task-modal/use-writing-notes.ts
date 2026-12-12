"use client";

import { useRef, useState } from "react";

import { checkWriting, type WritingNote } from "../../../lib/backlog/writing-notes";

/** The notes the project's checker left on what was just saved; they stay until dismissed or the next save. */
export function useWritingNotes(projectId: string, cardId: string) {
  const request = useRef(0);
  const [result, setResult] = useState<{ projectId: string; cardId: string; notes: WritingNote[] } | null>(null);
  const notes = result && result.projectId === projectId && result.cardId === cardId ? result.notes : [];

  function dismiss() {
    request.current++;
    setResult(null);
  }

  async function noteSaved(fields: Record<string, string>) {
    setResult(null);
    const id = ++request.current;
    const findings = await checkWriting(projectId, fields).catch(() => []);
    if (id === request.current && findings.length > 0) setResult({ projectId, cardId, notes: findings });
  }

  return { notes, noteSaved, dismiss };
}

export type WritingNotesState = ReturnType<typeof useWritingNotes>;
