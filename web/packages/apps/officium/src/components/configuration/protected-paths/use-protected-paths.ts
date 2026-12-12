"use client";

import { useCallback, useEffect, useState } from "react";

import { isConflict } from "../../../lib/backlog/types";
import { messageOf } from "../../../lib/configuration/project-api";
import {
  getProtectedPaths,
  MAX_PROTECTED_ENTRIES,
  MAX_PROTECTED_TEXT,
  setProtectedPaths,
  type ProtectedPathDraft,
  type ProtectedPathsSettings,
} from "../../../lib/configuration/protected-paths";

export interface ProtectedPathsDraft {
  enabled: boolean;
  entries: ProtectedPathDraft[];
}

const draftOf = (s: ProtectedPathsSettings): ProtectedPathsDraft => ({
  enabled: s.enabled,
  entries: s.entries.map(({ glob, reason }) => ({ glob, reason })),
});
const okText = (text: string) => text.trim() !== "" && text.length <= MAX_PROTECTED_TEXT;

/** The perimeter: read by every member, edited as a draft and saved by the owner under its version. */
export function useProtectedPaths(projectId: string) {
  const [settings, setSettings] = useState<ProtectedPathsSettings | null>(null);
  const [draft, setDraft] = useState<ProtectedPathsDraft>({ enabled: false, entries: [] });
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    getProtectedPaths(projectId).then(
      (value) => {
        if (cancelled) return;
        setSettings(value);
        setDraft(draftOf(value));
        setLoadError(null);
      },
      (err: unknown) => !cancelled && setLoadError(messageOf(err)),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, attempt]);

  const edit = useCallback((next: ProtectedPathsDraft) => {
    setDraft(next);
    setSaved(false);
  }, []);

  const valid = draft.entries.length <= MAX_PROTECTED_ENTRIES && draft.entries.every((e) => okText(e.glob) && okText(e.reason));
  const unchanged = settings === null || JSON.stringify(draftOf(settings)) === JSON.stringify(draft);

  async function save() {
    if (!settings || !valid) return;
    setSaving(true);
    setSaved(false);
    setConflict(false);
    setSaveError(null);
    try {
      const result = await setProtectedPaths(projectId, { expectedVersion: settings.version, ...draft });
      const next = isConflict(result) ? result.current : result;
      setSettings(next);
      setDraft(draftOf(next));
      if (isConflict(result)) setConflict(true);
      else setSaved(true);
    } catch (err) {
      setSaveError(messageOf(err));
    } finally {
      setSaving(false);
    }
  }

  return {
    settings,
    draft,
    loadError,
    saving,
    saved,
    conflict,
    saveError,
    valid,
    unchanged,
    edit,
    save,
    cancel: () => settings && setDraft(draftOf(settings)),
    retry: () => setAttempt((n) => n + 1),
  };
}
