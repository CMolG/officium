"use client";

import { EyeOff } from "lucide-react";
import { useState } from "react";

import { Button, Note, Select, Text, Textarea } from "@javadaba/ui";

import { useReadOnly, useWritePermission } from "../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../lib/backlog/repository";
import type { CardDetail } from "../../lib/backlog/types";
import {
  MAX_HOLDOUT_CHECKS,
  MAX_HOLDOUT_TEXT,
  holdoutChecksOn,
  type HoldoutDraft,
  type HoldoutKind,
} from "../../lib/backlog/holdout-checks";
import { SectionHeading } from "./SectionHeading";

const KIND_OPTIONS = [
  { value: "scenario", label: "Scenario" },
  { value: "command", label: "Command" },
];

interface Props {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  onChanged: (next: CardDetail) => void | Promise<void>;
}

const messageOf = (err: unknown) => (err instanceof Error ? err.message : "Couldn't reach the Officium API.");

/**
 * A card's holdout checks (card://JAVA-2156): scenarios or commands the agent that builds the card is never shown and
 * the reviewer answers at Review. A person sees them at every status. With the project's setting off the section is one
 * line and a switch, so nobody wonders where the checks went.
 */
export function HoldoutChecksSection({ projectId, repository, detail, onChanged }: Props) {
  const readOnly = useReadOnly();
  const canWrite = useWritePermission();
  const [kind, setKind] = useState<HoldoutKind>("scenario");
  const [text, setText] = useState("");
  const [editing, setEditing] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const on = holdoutChecksOn(detail);
  const checks = detail.holdoutChecks ?? [];
  const drafts: HoldoutDraft[] = checks.map((c) => ({ kind: c.kind, text: c.text }));

  async function run(action: () => Promise<void>) {
    if (!canWrite.current) return;
    setBusy(true);
    setError(null);
    try {
      await action();
      await onChanged(await repository.getCard(projectId, detail.id));
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  const replace = (next: HoldoutDraft[]) => run(async () => void (await repository.setHoldoutChecks(projectId, detail.id, next)));

  function reset() {
    setText("");
    setKind("scenario");
    setEditing(null);
  }

  async function save() {
    const draft = { kind, text: text.trim() };
    await replace(editing === null ? [...drafts, draft] : drafts.map((d, i) => (i === editing ? draft : d)));
    reset();
  }

  function edit(index: number) {
    setEditing(index);
    setKind(drafts[index].kind);
    setText(drafts[index].text);
  }

  const toggle = (enabled: boolean) => run(() => repository.setHoldoutChecksEnabled(projectId, enabled));

  return (
    <section aria-label="Holdout checks" data-testid="holdout-checks-section" className="flex flex-col gap-3">
      <SectionHeading icon={<EyeOff size={16} />}>{on ? `Holdout checks · ${checks.length}` : "Holdout checks"}</SectionHeading>
      {!on ? (
        <div className="flex flex-row flex-wrap items-center gap-3">
          <Text className="min-w-0 flex-1 text-sm text-[color:var(--jd-muted)]">
            {readOnly ? "Off for this project." : "Off for this project. Turn them on to keep checks the implementer never sees for the reviewer to answer."}
          </Text>
          {!readOnly && <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={busy} onClick={() => void toggle(true)}>
            Turn on
          </Button>}
        </div>
      ) : (
        <>
          <Text as="p" className="text-sm text-[color:var(--jd-muted)]">
            Hidden from the agent that works this card in To do and Doing. The reviewer answers each one at Review.
          </Text>
          {checks.length === 0 && <Text className="text-sm">No holdout checks yet.</Text>}
          <ul className="flex flex-col gap-2">
            {checks.map((check, index) => (
              <li key={check.id} data-testid="holdout-check"
                className="flex min-w-0 flex-row flex-wrap items-start gap-2 rounded-[var(--radius-jd-md)] border border-[color:var(--jd-line)] p-3">
                <Text className="text-sm font-semibold">{check.label}</Text>
                <Text className="text-xs uppercase text-[color:var(--jd-muted)]">{check.kind}</Text>
                <Text className="min-w-0 basis-full break-words text-sm sm:basis-0 sm:flex-1">{check.text}</Text>
                {!readOnly && <>
                  <Button type="button" register="ui" size="sm" variant="ghost" className="h-11 px-3" disabled={busy}
                    aria-label={`Edit ${check.label}`} onClick={() => edit(index)}>
                    Edit
                  </Button>
                  <Button type="button" register="ui" size="sm" variant="ghost" className="h-11 px-3" disabled={busy}
                    aria-label={`Remove ${check.label}`} onClick={() => void replace(drafts.filter((_, i) => i !== index))}>
                    Remove
                  </Button>
                </>}
              </li>
            ))}
          </ul>
          {!readOnly && (editing !== null || checks.length < MAX_HOLDOUT_CHECKS) && (
            <div className="flex flex-col gap-2">
              <Select aria-label="Kind of check" value={kind} onChange={(v) => setKind(v as HoldoutKind)} options={KIND_OPTIONS} className="w-full sm:w-48" />
              <Textarea aria-label="Holdout check text" value={text} maxLength={MAX_HOLDOUT_TEXT} rows={3}
                placeholder={kind === "command" ? "curl -s /health returns 200" : "Given an empty cart, checkout is refused"}
                onChange={(e) => setText(e.target.value)} />
              <div className="flex flex-row flex-wrap gap-2">
                <Button type="button" register="ui" className="min-h-11" disabled={busy || text.trim() === ""} onClick={() => void save()}>
                  {editing === null ? "Add check" : "Save check"}
                </Button>
                {editing !== null && (
                  <Button type="button" register="ui" variant="outline" className="min-h-11" onClick={reset}>
                    Cancel
                  </Button>
                )}
              </div>
            </div>
          )}
          {!readOnly && <div>
            <Button type="button" register="ui" size="sm" variant="ghost" className="h-11 px-2" disabled={busy} onClick={() => void toggle(false)}>
              Turn off for this project
            </Button>
          </div>}
        </>
      )}
      {error && <Note tone="danger">{error}</Note>}
    </section>
  );
}
