"use client";

// card://JAVA-1385 [temporary]: moved from TaskModal, which React Compiler skips
"use no memo";

import { useLayoutEffect, useRef, useState } from "react";

import type { MarkdownChange } from "@javadaba/rich-text";

import { useWritePermission } from "../../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../../lib/backlog/repository";
import { isConflict, type CardDetail } from "../../../lib/backlog/types";
import type { OnChanged, ReportConflict } from "./types";
import type { WritingNotesState } from "./use-writing-notes";

type EditableText = "description" | "actionPlan";
type EditBaseline = Pick<CardDetail, "id" | "version" | "title" | EditableText>;
type TextPatch = Partial<Record<EditableText | "title", string>>;

export interface CardTextEditingInput {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  onChanged: OnChanged;
  reportConflict: ReportConflict;
  setError: (message: string | null) => void;
  writing: WritingNotesState;
}

/** Editing the title and the two texts: the drafts, the save and the guard against losing them. */
export function useCardTextEditing({ projectId, repository, detail, onChanged, reportConflict, setError, writing }: CardTextEditingInput) {
  const canWrite = useWritePermission();
  const [baseline, setBaseline] = useState<EditBaseline | null>(null);
  const activeEdit = useRef<EditBaseline | null>(null);
  const [focusField, setFocusField] = useState<EditableText>("description");
  const [titleDraft, setTitleDraft] = useState(detail.title);
  const [textDrafts, setTextDrafts] = useState<Partial<Record<EditableText, MarkdownChange>>>({});
  const [unsavedNotice, setUnsavedNotice] = useState(false);
  const [saving, setSaving] = useState(false);
  const writeInFlight = useRef(false);
  const isEditing = baseline?.id === detail.id;
  const titleBlank = titleDraft.trim() === "";
  const dirty =
    titleDraft.trim() !== baseline?.title
    || Boolean(textDrafts.description?.changed)
    || Boolean(textDrafts.actionPlan?.changed);

  useLayoutEffect(() => () => {
    activeEdit.current = null;
  }, [projectId, detail.id]);

  function startEditing(field: EditableText = "description") {
    if (!canWrite.current || writeInFlight.current) return;
    // Live detail keeps refreshing behind the editor. The draft keeps the version it opened on.
    const { id, version, title, description, actionPlan } = detail;
    const original = { id, version, title, description, actionPlan };
    activeEdit.current = original;
    setBaseline(original);
    setTitleDraft(detail.title);
    setTextDrafts({});
    setFocusField(field);
    setUnsavedNotice(false);
  }

  function cancelEditing() {
    activeEdit.current = null;
    setBaseline(null);
    setTextDrafts({});
    setUnsavedNotice(false);
  }

  async function saveEdits() {
    if (!baseline || !isEditing || !canWrite.current || titleBlank || writeInFlight.current) return;
    const patch: TextPatch = {};
    if (titleDraft.trim() !== baseline.title) patch.title = titleDraft.trim();
    if (textDrafts.description?.changed) patch.description = textDrafts.description.markdown;
    if (textDrafts.actionPlan?.changed) patch.actionPlan = textDrafts.actionPlan.markdown;
    // Nothing changed: nothing to send. Saving the same content is not an edit (2026-09-23).
    if (Object.keys(patch).length === 0) {
      cancelEditing();
      return;
    }
    await submit(baseline, patch, baseline.version);
  }

  async function submit(original: EditBaseline, patch: TextPatch, expectedVersion: number) {
    if (activeEdit.current !== original || !canWrite.current || writeInFlight.current) return;
    writeInFlight.current = true;
    setSaving(true);
    try {
      const result = await repository.updateCard(projectId, original.id, { expectedVersion, ...patch });
      if (activeEdit.current !== original || !canWrite.current) return;
      if (isConflict(result)) {
        reportConflict(result, () => submit(original, patch, result.current.version), () => {
          if (activeEdit.current === original) cancelEditing();
        });
        return;
      }
      const changed = onChanged({ ...detail, ...result });
      // Asked after the save went through: a note never holds a save back (card://JAVA-2395).
      void writing.noteSaved({ ...(patch.description !== undefined && { description: patch.description }), ...(patch.actionPlan !== undefined && { actionPlan: patch.actionPlan }) });
      await changed;
      if (activeEdit.current === original) cancelEditing();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Couldn't save the card.");
    } finally {
      writeInFlight.current = false;
      setSaving(false);
    }
  }

  /** Unsaved text is never thrown away by a stray Escape or click outside: the person decides. */
  function guardUnsaved(event: Event) {
    if (!isEditing) return;
    event.preventDefault();
    // Escape inside the link box, or while the text-style menu is open, only closes that.
    if (event.target instanceof Element && event.target.closest("[role='toolbar']")) return;
    if (document.querySelector("[data-jd-floating-layer]")) return;
    if (dirty) setUnsavedNotice(true);
    else cancelEditing();
  }

  /** A press in a floating panel of the editor (the text-style menu) is not a press outside. */
  function onInteractOutside(event: Event) {
    if (event.target instanceof Element && event.target.closest("[data-jd-floating-layer]")) return;
    if (isEditing && dirty) {
      event.preventDefault();
      setUnsavedNotice(true);
    }
  }

  return {
    isEditing,
    baseline: isEditing ? baseline : null,
    focusField,
    titleDraft,
    setTitleDraft,
    setTextDrafts,
    unsavedNotice,
    saving,
    writing,
    titleBlank,
    startEditing,
    cancelEditing,
    saveEdits,
    guardUnsaved,
    onInteractOutside,
  };
}

export type CardTextEditing = ReturnType<typeof useCardTextEditing>;
