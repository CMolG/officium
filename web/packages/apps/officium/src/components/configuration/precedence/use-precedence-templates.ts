"use client";

import { useEffect, useState } from "react";

import { isConflict } from "../../../lib/backlog/types";
import { messageOf } from "../../../lib/configuration/project-api";
import { previewPrecedence, type PrecedenceList, type PrecedencePreview } from "../../../lib/configuration/precedence";
import {
  fillTemplate,
  importPrecedenceTemplate,
  isUnfilled,
  listPrecedenceTemplates,
  refusalTarget,
  type PrecedenceTemplate,
  type RefusalTarget,
} from "../../../lib/configuration/precedence-templates";

export type TemplatesPhase = "loading" | "error" | "list" | "filling" | "adding" | "added";

const DEBOUNCE_MS = 300;

/**
 * The template dialog's state (JAVA-2003), in named phases: the templates load on mount, one is chosen and its fields filled,
 * each rule's preview follows the values (debounced), and one import goes out under the list's current version. A stale
 * version adopts the newer list and stays on the same values; a template that is gone returns to a reloaded list.
 */
export function usePrecedenceTemplates(projectId: string, version: number, savedCount: number, onAdded: (list: PrecedenceList) => void) {
  const [phase, setPhase] = useState<TemplatesPhase>("loading");
  const [templates, setTemplates] = useState<PrecedenceTemplate[]>([]);
  const [chosen, setChosen] = useState<PrecedenceTemplate | null>(null);
  const [values, setValues] = useState<Record<string, string>>({});
  const [previews, setPreviews] = useState<(PrecedencePreview | null)[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [refusal, setRefusal] = useState<RefusalTarget | null>(null);
  const [conflict, setConflict] = useState(false);
  const [gone, setGone] = useState(false);
  const [added, setAdded] = useState(0);
  const [attempt, setAttempt] = useState(0);
  const [currentVersion, setCurrentVersion] = useState(version);

  useEffect(() => {
    let cancelled = false;
    listPrecedenceTemplates(projectId).then(
      (value) => {
        if (cancelled) return;
        setTemplates(value);
        setPhase("list");
      },
      (err: unknown) => {
        if (cancelled) return;
        setError(messageOf(err));
        setPhase("error");
      },
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, attempt]);

  useEffect(() => {
    if (!chosen) return;
    let cancelled = false;
    const timer = setTimeout(() => {
      fillTemplate(chosen, values).forEach((rule, at) => {
        if (isUnfilled(rule)) return;
        previewPrecedence(projectId, rule).then(
          (preview) => !cancelled && setPreviews((all) => all.map((p, i) => (i === at ? preview : p))),
          () => undefined,
        );
      });
    }, DEBOUNCE_MS);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [projectId, chosen, values]);

  const reload = () => {
    setPhase("loading");
    setError(null);
    setAttempt((n) => n + 1);
  };

  function choose(template: PrecedenceTemplate) {
    setChosen(template);
    setPreviews(template.rules.map(() => null));
    setValues({});
    setRefusal(null);
    setConflict(false);
    setGone(false);
    setPhase("filling");
  }

  function back() {
    setChosen(null);
    setRefusal(null);
    setConflict(false);
    setPhase("list");
  }

  function setValue(key: string, value: string) {
    setValues((all) => ({ ...all, [key]: value }));
    setPreviews((all) => all.map(() => null));
    setRefusal(null);
  }

  async function add() {
    if (!chosen || phase !== "filling") return;
    setPhase("adding");
    setRefusal(null);
    setConflict(false);
    try {
      const result = await importPrecedenceTemplate(projectId, { expectedVersion: currentVersion, presetKey: chosen.presetKey, templateId: chosen.id, values });
      if (isConflict(result)) {
        setCurrentVersion(result.current.version);
        onAdded(result.current);
        setConflict(true);
        setPhase("filling");
        return;
      }
      setCurrentVersion(result.version);
      setAdded(chosen.rules.length);
      onAdded(result);
      setPhase("added");
    } catch (err) {
      const target = refusalTarget(err, savedCount, chosen);
      if (target.kind === "gone") {
        setGone(true);
        setChosen(null);
        reload();
        return;
      }
      setRefusal(target);
      setPhase("filling");
    }
  }

  const refused = previews.some((p) => p !== null && p.refusals.length > 0);
  return { phase, templates, chosen, values, previews, error, refusal, conflict, gone, added, refused, choose, back, setValue, add, retry: reload };
}
