"use client";

import { useEffect, useState } from "react";

import { isConflict } from "../../../lib/backlog/types";
import { messageOf } from "../../../lib/configuration/project-api";
import { getSharing, setSharing, type SharingSettings } from "../../../lib/configuration/sharing";

/**
 * A project's sharing settings: read by every member, edited as a draft and saved by the owner under their version.
 */
export function useSharing(projectId: string) {
  const [settings, setSettings] = useState<SharingSettings | null>(null);
  const [draft, setDraft] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    getSharing(projectId).then(
      (value) => {
        if (cancelled) return;
        setSettings(value);
        setDraft(value.showWho);
        setLoadError(null);
      },
      (err: unknown) => !cancelled && setLoadError(messageOf(err)),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, attempt]);

  async function save() {
    if (!settings) return;
    setSaving(true);
    setSaved(false);
    setConflict(false);
    setSaveError(null);
    try {
      const result = await setSharing(projectId, { showWho: draft, expectedVersion: settings.version });
      if (isConflict(result)) {
        setSettings(result.current);
        setDraft(result.current.showWho);
        setConflict(true);
      } else {
        setSettings(result);
        setDraft(result.showWho);
        setSaved(true);
      }
    } catch (err) {
      setSaveError(messageOf(err));
    } finally {
      setSaving(false);
    }
  }

  return {
    ready: settings !== null,
    draft,
    loadError,
    saving,
    saved,
    conflict,
    saveError,
    unchanged: (settings?.showWho ?? true) === draft,
    edit: (value: boolean) => {
      setDraft(value);
      setSaved(false);
    },
    save,
    cancel: () => setDraft(settings?.showWho ?? true),
    retry: () => setAttempt((n) => n + 1),
  };
}
