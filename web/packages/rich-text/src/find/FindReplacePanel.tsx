"use client";

import { useEditorState, type Editor } from "@tiptap/react";
import { ChevronDown, ChevronUp, X } from "lucide-react";
import { useEffect, useRef, useState, type KeyboardEvent } from "react";

import { Button, IconButton, Input, Text, Toggle } from "@javadaba/ui";

import { findState } from "./find-replace";

export interface FindReplaceLabels {
  panel: string;
  find: string;
  replace: string;
  matchCase: string;
  regex: string;
  previous: string;
  next: string;
  close: string;
  replaceOne: string;
  replaceAll: string;
  noResults: string;
  invalid: string;
  count: (current: number, total: number) => string;
}

export const DEFAULT_FIND_LABELS: FindReplaceLabels = {
  panel: "Find and replace",
  find: "Find",
  replace: "Replace with",
  matchCase: "Match case",
  regex: "Regular expression",
  previous: "Previous match",
  next: "Next match",
  close: "Close find and replace",
  replaceOne: "Replace",
  replaceAll: "Replace all",
  noResults: "No results",
  invalid: "Invalid regular expression",
  count: (current, total) => `${current} of ${total}`,
};

/** Scrolls the current match into view without moving the page more than it must. */
function useRevealCurrent(editor: Editor, current: number) {
  useEffect(() => {
    editor.view.dom.querySelector(".jd-find-current")?.scrollIntoView({ block: "nearest" });
  }, [editor, current]);
}

function statusOf(labels: FindReplaceLabels, find: ReturnType<typeof findState>): string {
  if (find.error) return labels.invalid;
  if (!find.query) return "";
  return find.matches.length === 0 ? labels.noResults : labels.count(find.current + 1, find.matches.length);
}

/**
 * The find-and-replace bar of a page (JAVA-813): pinned above the body rather than floating over
 * the text, so it never covers the match it points at. Mod+F is not handled here, so a second press
 * reaches the browser's own find. A page that cannot be edited finds and counts but shows no replace.
 */
export function FindReplacePanel({ editor, labels = DEFAULT_FIND_LABELS }: { editor: Editor; labels?: FindReplaceLabels }) {
  const find = useEditorState({ editor, selector: ({ editor: e }) => findState(e) });
  const [replacement, setReplacement] = useState("");
  const field = useRef<HTMLInputElement>(null);
  const editable = editor.isEditable;
  useEffect(() => field.current?.focus(), []);
  useRevealCurrent(editor, find.current);

  const close = () => {
    editor.commands.closeFind();
    editor.commands.focus();
  };
  // A replace can leave the button disabled (no match left), which drops focus to the page; keep it in the bar.
  const replaceWith = (command: "replaceCurrent" | "replaceAll") => {
    editor.commands[command](replacement);
    field.current?.focus();
  };
  const onFindKey =(event: KeyboardEvent) => {
    if (event.key === "Enter") {
      event.preventDefault();
      if (event.shiftKey) editor.commands.findPrevious();
      else editor.commands.findNext();
    }
  };
  const onKeyDown = (event: KeyboardEvent) => {
    if (event.key === "Escape") {
      event.preventDefault();
      close();
    }
  };
  const none = find.matches.length === 0;

  return (
    <div
      role="search"
      aria-label={labels.panel}
      onKeyDown={onKeyDown}
      className="jd-find-panel flex flex-col gap-2 border-b border-[color:var(--jd-line)] bg-[color:var(--jd-page)] px-3 py-2"
    >
      <div className="flex flex-row flex-wrap items-center gap-2">
        <Input
          ref={field}
          value={find.query}
          onChange={(event) => editor.commands.setFind({ query: event.target.value })}
          onKeyDown={onFindKey}
          aria-label={labels.find}
          placeholder={labels.find}
          spellCheck={false}
          className="min-w-40 flex-1"
        />
        <Text aria-live="polite" className="min-w-24 text-sm text-[color:var(--jd-muted)]">
          {statusOf(labels, find)}
        </Text>
        <IconButton aria-label={labels.previous} disabled={none} onClick={() => editor.commands.findPrevious()}>
          <ChevronUp size={16} aria-hidden />
        </IconButton>
        <IconButton aria-label={labels.next} disabled={none} onClick={() => editor.commands.findNext()}>
          <ChevronDown size={16} aria-hidden />
        </IconButton>
        <Toggle
          size="sm"
          pressed={find.caseSensitive}
          onPressedChange={(caseSensitive) => editor.commands.setFind({ caseSensitive })}
          aria-label={labels.matchCase}
        >
          Aa
        </Toggle>
        <Toggle
          size="sm"
          pressed={find.regex}
          onPressedChange={(regex) => editor.commands.setFind({ regex })}
          aria-label={labels.regex}
        >
          .*
        </Toggle>
        <IconButton aria-label={labels.close} onClick={close}>
          <X size={16} aria-hidden />
        </IconButton>
      </div>
      {editable && (
        <div className="flex flex-row flex-wrap items-center gap-2">
          <Input
            value={replacement}
            onChange={(event) => setReplacement(event.target.value)}
            aria-label={labels.replace}
            placeholder={labels.replace}
            spellCheck={false}
            className="min-w-40 flex-1"
          />
          <Button register="ui" size="sm" variant="outline" disabled={none} onClick={() => replaceWith("replaceCurrent")}>
            {labels.replaceOne}
          </Button>
          <Button register="ui" size="sm" variant="outline" disabled={none} onClick={() => replaceWith("replaceAll")}>
            {labels.replaceAll}
          </Button>
        </div>
      )}
    </div>
  );
}
