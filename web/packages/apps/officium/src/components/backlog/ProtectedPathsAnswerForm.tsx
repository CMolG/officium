"use client";

import { useState } from "react";

import { Button, Textarea } from "@javadaba/ui";

import { answerErrorMessage, MAX_NOTE_LENGTH, type CardRequest } from "../../lib/backlog/card-requests";
import type { BacklogRepository } from "../../lib/backlog/repository";
import { MEMORY_BACKEND, projectRequest } from "../../lib/configuration/project-api";
import { protectedPathsAnswerCall, type ProtectedPathsAnswer } from "../../lib/configuration/protected-paths";
import { useCopy } from "../../lib/i18n/use-copy";

/** The two answers on a held change (JAVA-2159): allow it, or send the card back. A person answers; an optional note rides along. */
export function ProtectedPathsAnswerForm({
  projectId,
  request,
  repository,
  onAnswered,
}: {
  projectId: string;
  request: Pick<CardRequest, "id" | "cardKey">;
  repository: BacklogRepository;
  onAnswered: (sent: boolean) => void;
}) {
  const t = useCopy().configuration.protectedPaths.hold;
  const [note, setNote] = useState("");
  const [sending, setSending] = useState<ProtectedPathsAnswer | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function send(answer: ProtectedPathsAnswer) {
    setSending(answer);
    setError(null);
    try {
      if (MEMORY_BACKEND) await repository.answerRequest(projectId, request.id, answer === "allow" ? "done" : "declined", note);
      else await projectRequest(...protectedPathsAnswerCall(projectId, request.cardKey, answer, note));
      onAnswered(true);
    } catch (err) {
      setError(answerErrorMessage(err));
    } finally {
      setSending(null);
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <label className="flex flex-col gap-1 text-sm font-medium">
        <span>{t.noteLabel}</span>
        <Textarea value={note} onChange={(e) => setNote(e.target.value)} rows={2} maxLength={MAX_NOTE_LENGTH} disabled={sending !== null} />
      </label>
      <div className="flex flex-row flex-wrap items-center gap-2">
        <Button type="button" register="ui" className="min-h-11" disabled={sending !== null} onClick={() => void send("allow")}>
          {t.allow}
        </Button>
        <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={sending !== null} onClick={() => void send("sendBack")}>
          {t.sendBack}
        </Button>
      </div>
      {error && <p role="alert" className="text-sm font-medium text-[color:var(--jd-ink)]">{error}</p>}
    </div>
  );
}
