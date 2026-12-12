import { useEffect, useRef } from "react";
import { Button, Note, Text } from "@javadaba/ui";

import type { WritingNote } from "../../../lib/backlog/writing-notes";
import { highlightWritingNote, revealWritingPassage } from "./writing-note-highlight";

const FIELD_LABEL: Record<string, string> = { description: "Description", actionPlan: "Action plan", text: "Comment" };

export function WritingNotes({ notes, onDismiss, field, reveal = false, source, className }: {
  notes: readonly WritingNote[];
  onDismiss: () => void;
  field?: WritingNote["field"];
  reveal?: boolean;
  source?: { id: string; markdown: string };
  className?: string;
}) {
  const box = useRef<HTMLDivElement>(null);
  const clearPreview = useRef<(() => void) | undefined>(undefined);
  const clearReveal = useRef<(() => void) | undefined>(undefined);
  const sourceId = source?.id;
  const markdown = source?.markdown;
  const findings = field === undefined ? notes : notes.filter((note) => note.field === field);
  const count = findings.length;
  const summary = count === 0 ? "" : `Saved with ${count} writing ${count === 1 ? "note" : "notes"}`;

  useEffect(() => {
    if (reveal && count > 0) box.current?.scrollIntoView?.({ block: "nearest", behavior: "instant" });
  }, [reveal, notes, count]);

  useEffect(() => () => {
    clearPreview.current?.();
    clearReveal.current?.();
  }, [notes, sourceId, markdown]);

  function clearPassage() {
    clearPreview.current?.();
    clearReveal.current?.();
    clearPreview.current = undefined;
    clearReveal.current = undefined;
  }

  function showPassage(origin: HTMLElement, note: WritingNote, activate = false) {
    clearPassage();
    const passage = source && highlightWritingNote(origin, source, note);
    if (!passage) return;
    if (activate) clearReveal.current = revealWritingPassage(origin, passage);
    else clearPreview.current = passage.clear;
  }

  return (
    <>
      <div role="status" className="sr-only">{summary}</div>
      {summary && (
        <div ref={box} className={className}>
          <Note tone="neutral" icon={null}>
            <div className="flex min-w-0 flex-col gap-1" data-testid="writing-notes">
              <Text aria-hidden="true" className="font-bold">{summary}</Text>
              {findings.map((note, index) => {
                const location = `${FIELD_LABEL[note.field] ?? note.field}, line ${note.line}`;
                return source ? (
                  <Button
                    key={index} type="button" register="ui" variant="ghost" size="sm"
                    className="min-h-11 max-w-full justify-start self-start whitespace-normal px-0 text-left font-normal"
                    aria-controls={source.id}
                    onFocus={(event) => showPassage(event.currentTarget, note)}
                    onBlur={() => clearPreview.current?.()}
                    onClick={(event) => showPassage(event.currentTarget, note, true)}
                  >
                    <Text className="wrap-anywhere"><Text className="underline underline-offset-2">{location}</Text>{`: ${note.message}`}</Text>
                  </Button>
                ) : <Text key={index} className="wrap-anywhere">{`${location}: ${note.message}`}</Text>;
              })}
              <Button type="button" register="ui" variant="ghost" size="sm" className="min-h-11 self-start" onClick={() => {
                clearPassage();
                onDismiss();
              }}>
                <Text>Dismiss</Text>
              </Button>
            </div>
          </Note>
        </div>
      )}
    </>
  );
}
