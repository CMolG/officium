"use client";

import { useCallback, useEffect, useState } from "react";

import { isConflict } from "../../../lib/backlog/types";
import { messageOf } from "../../../lib/configuration/project-api";
import { getWakeReasons, setWakeReasons, type WakeReasonDraft, type WakeReasonSettings } from "../../../lib/configuration/wake-reasons";

const draftOf = (s: WakeReasonSettings): WakeReasonDraft[] => s.reasons.map(({ id, name, hint }) => ({ id, name, hint: hint ?? "" }));
const ID = /^[a-z][a-z0-9-]{0,39}$/;

/** The wake-reason list: read by every member, edited as a draft and saved by the owner under its version. */
export function useWakeReasons(projectId: string) {
  const [settings, setSettings] = useState<WakeReasonSettings | null>(null);
  const [draft, setDraft] = useState<WakeReasonDraft[]>([]);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    getWakeReasons(projectId).then(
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

  const edit = useCallback((next: WakeReasonDraft[]) => {
    setDraft(next);
    setSaved(false);
  }, []);

  const names = draft.map((r) => r.name.trim().toLowerCase());
  const valid = draft.every((r, i) => ID.test(r.id) && r.name.trim() !== "" && draft.findIndex((o) => o.id === r.id) === i && names.indexOf(names[i]) === i);
  const unchanged = settings === null || JSON.stringify(draftOf(settings)) === JSON.stringify(draft);

  async function save() {
    if (!settings || !valid) return;
    setSaving(true);
    setSaved(false);
    setConflict(false);
    setSaveError(null);
    try {
      const result = await setWakeReasons(projectId, { expectedVersion: settings.version, reasons: draft });
      if (isConflict(result)) {
        setSettings(result.current);
        setDraft(draftOf(result.current));
        setConflict(true);
      } else {
        setSettings(result);
        setDraft(draftOf(result));
        setSaved(true);
      }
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
