"use client";
import { useEffect, useState } from "react";
import { isConflict } from "../../../lib/backlog/types";
import {
  getCapabilityRules,
  setCapabilityRules,
  type CapabilityRule,
  type CapabilityRuleSettings,
} from "../../../lib/configuration/capability-rules";
import { messageOf } from "../../../lib/configuration/project-api";

export function useCapabilityRules(projectId: string) {
  const [settings, setSettings] = useState<CapabilityRuleSettings | null>(null);
  const [draft, setDraft] = useState<CapabilityRule[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [conflict, setConflict] = useState(false);
  const [removed, setRemoved] = useState<{
    rule: CapabilityRule;
    index: number;
  } | null>(null);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let live = true;
    getCapabilityRules(projectId).then(
      (value) => {
        if (live) {
          setSettings(value);
          setDraft(value.rules);
          setError(null);
          setConflict(false);
          setRemoved(null);
        }
      },
      (err) => {
        if (live) setError(messageOf(err));
      },
    );
    return () => {
      live = false;
    };
  }, [projectId, attempt]);
  const valid =
    draft.every(
      (r) => r.name.trim() && r.capability.trim() && (r.category || r.signal),
    ) && new Set(draft.map((r) => r.name.trim())).size === draft.length;
  const unchanged =
    settings === null ||
    JSON.stringify(settings.rules) === JSON.stringify(draft);
  async function save() {
    if (saving || !settings || !valid || conflict) return;
    setSaving(true);
    setError(null);
    setSaved(false);
    try {
      const result = await setCapabilityRules(projectId, {
        expectedVersion: settings.version,
        rules: draft,
      });
      if (isConflict(result)) {
        setConflict(true);
      } else {
        setSettings(result);
        setDraft(result.rules);
        setSaved(true);
        setRemoved(null);
      }
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setSaving(false);
    }
  }
  function remove(index: number) {
    if (saving) return;
    setRemoved({ rule: draft[index], index });
    setDraft(draft.filter((_, i) => i !== index));
    setSaved(false);
  }
  function undoRemove() {
    if (saving || !removed) return;
    const next = [...draft];
    next.splice(removed.index, 0, removed.rule);
    setDraft(next);
    setRemoved(null);
  }
  return {
    removed,
    remove,
    undoRemove,
    settings,
    draft,
    error,
    saving,
    saved,
    conflict,
    valid,
    unchanged,
    save,
    edit: (rules: CapabilityRule[]) => {
      if (saving) return;
      setDraft(rules);
      setSaved(false);
    },
    reload: () => {
      if (!saving) setAttempt((n) => n + 1);
    },
    cancel: () => {
      if (!saving && settings) {
        setDraft(settings.rules);
        setSaved(false);
        setRemoved(null);
      }
    },
  };
}
