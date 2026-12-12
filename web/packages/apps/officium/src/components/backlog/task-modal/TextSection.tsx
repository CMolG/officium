"use client";

import { useId, type ReactNode } from "react";
import { Edit3 } from "lucide-react";

import { useReadOnly } from "../../../lib/backlog/read-only-context";

import { Button, Text } from "@javadaba/ui";
import { MarkdownEditor, MarkdownView, type MarkdownChange } from "@javadaba/rich-text";

import { SectionHeading } from "../SectionHeading";
import { headerLinesApart } from "../../../lib/backlog/plan-header";
import { CHANGELOG_STEP } from "../../../lib/backlog/plan-suggestion";
import { usePlanSuggestion } from "./use-plan-suggestion";
import { WritingNotes } from "./WritingNotes";
import type { WritingNotesState } from "./use-writing-notes";

/**
 * One of the card's two texts: formatted when read, the ecosystem's editor when edited. Hosted by a Refine slot
 * (JAVA-1592), the slot's numbered heading is the only heading and the header lines read on their own lines.
 */
export function TextSection({
  title,
  icon,
  markdown,
  editing,
  editorKey,
  autoFocus,
  empty,
  startLabel,
  placeholder,
  hosted = false,
  suggestChangelog = false,
  writing,
  revealNotes,
  onStart,
  onChange,
  onSubmit,
}: {
  title: string;
  icon: ReactNode;
  markdown: string;
  editing: boolean;
  editorKey: string;
  autoFocus: boolean;
  empty: string;
  startLabel: string;
  placeholder: string;
  hosted?: boolean;
  /** Offers the changelog step while the plan lacks one (JAVA-2400). */
  suggestChangelog?: boolean;
  writing: WritingNotesState;
  revealNotes: boolean;
  onStart: () => void;
  onChange: (change: MarkdownChange) => void;
  onSubmit: () => void;
}) {
  // A viewer reads the section: the first step it offers an editor is not offered to them.
  const readOnly = useReadOnly();
  const sourceId = useId();
  const suggestion = usePlanSuggestion(suggestChangelog && editing, markdown, onChange);
  return (
    <section aria-label={title} className="flex flex-col gap-3">
      {!hosted && <SectionHeading icon={icon}>{title}</SectionHeading>}
      {editing ? (
        <div onKeyDownCapture={suggestion.onKeyDownCapture} className="flex flex-col gap-2">
        <MarkdownEditor
          key={`${editorKey}-${markdown}-${suggestion.kept}`}
          value={suggestion.kept > 0 ? suggestion.draft : markdown}
          onChange={suggestion.track}
          onSubmit={onSubmit}
          label={title}
          placeholder={placeholder}
          autoFocus={autoFocus || suggestion.kept > 0}
          contentClassName="min-h-40"
          data-testid={`editor-${editorKey}`}
        />
        {suggestion.visible && (
          <div role="note" className="flex flex-row flex-wrap items-center gap-x-3 text-sm text-[color:var(--jd-muted)]">
            <Text>Suggested step: {CHANGELOG_STEP}</Text>
            <Text>Tab keeps it, Esc leaves your text as it is</Text>
          </div>
        )}
        </div>
      ) : markdown.trim() ? (
        <MarkdownView id={sourceId} markdown={hosted ? headerLinesApart(markdown) : markdown} className="text-pretty text-base leading-relaxed text-[color:var(--jd-ink)]/85" />
      ) : (
        // An empty section says what goes here AND offers the first step (psicologia #2).
        <div className="flex flex-row flex-wrap items-center justify-between gap-3 rounded-[var(--radius-jd-lg)] border border-dashed border-[color:var(--jd-line)] px-4 py-3">
          <p className="text-sm text-[color:var(--jd-muted)]">{empty}</p>
          {!readOnly && (
            <Button type="button" register="ui" variant="outline" size="sm" onClick={onStart}>
              <Edit3 size={14} aria-hidden="true" /> {startLabel}
            </Button>
          )}
        </div>
      )}
      {!editing && (
        <WritingNotes notes={writing.notes} field={editorKey} source={{ id: sourceId, markdown }} reveal={revealNotes} onDismiss={writing.dismiss} />
      )}
    </section>
  );
}
