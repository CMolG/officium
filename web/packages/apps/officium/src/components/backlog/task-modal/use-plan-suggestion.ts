"use client";

import { useState, type KeyboardEvent } from "react";
import type { MarkdownChange } from "@javadaba/rich-text";

import { suggestsChangelogStep, withChangelogStep } from "../../../lib/backlog/plan-suggestion";

/**
 * The plan editor's one suggestion (card://JAVA-2400): the changelog step. Tab keeps it, Escape sets it aside and leaves
 * the person's text as it is. Keeping rewrites the draft and reopens the editor on it (`editorKey` changes), so the
 * change stays marked as changed even if the person later edits back to the text it opened with.
 */
export function usePlanSuggestion(enabled: boolean, saved: string, onChange: (change: MarkdownChange) => void) {
  const [session, setSession] = useState({ enabled, saved, draft: saved, kept: 0, dismissed: false });
  // card://JAVA-2400: Cancel ends this edit's draft, acceptance, and dismissal together, before the editor renders again.
  if (session.enabled !== enabled || session.saved !== saved) {
    setSession({ enabled, saved, draft: saved, kept: 0, dismissed: false });
  }
  const { draft, kept, dismissed } = session;
  const visible = enabled && !dismissed && suggestsChangelogStep(draft);

  const keep = () => {
    const markdown = withChangelogStep(draft);
    setSession((current) => ({ ...current, draft: markdown, kept: current.kept + 1 }));
    onChange({ markdown, changed: true });
  };
  const onKeyDownCapture = (event: KeyboardEvent) => {
    if (event.shiftKey || event.altKey || event.ctrlKey || event.metaKey) return;
    if (!(event.target instanceof Element) || !event.target.closest('textarea, [contenteditable="true"]')) return;
    if (event.key !== "Tab" && event.key !== "Escape") return;
    // After Keep or dismissal, Tab leaves the field instead of indenting Tiptap's current list item.
    if (event.key === "Tab" && (kept > 0 || dismissed)) {
      event.stopPropagation();
      return;
    }
    if (!visible) return;
    event.preventDefault();
    event.stopPropagation();
    if (event.key === "Tab") keep();
    else setSession((current) => ({ ...current, dismissed: true }));
  };
  const track = (change: MarkdownChange) => {
    setSession((current) => ({ ...current, draft: change.markdown }));
    onChange({ markdown: change.markdown, changed: change.changed || kept > 0 });
  };
  return { visible, kept, keep, dismiss: () => setSession((current) => ({ ...current, dismissed: true })), onKeyDownCapture, track, draft };
}
