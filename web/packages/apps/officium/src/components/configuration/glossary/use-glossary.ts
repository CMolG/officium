"use client";

import { useCallback, useEffect, useState } from "react";

import { deleteTerm, getGlossary, setWritingChecker, upsertTerms, type Glossary, type GlossaryTerm, type TermDraft } from "../../../lib/configuration/glossary";
import { parseGlossaryCsv } from "../../../lib/configuration/glossary-csv";
import { messageOf } from "../../../lib/configuration/project-api";

/** A row being edited: the words it replaces are one comma-separated box. */
export interface TermRow {
  canonical: string;
  instead: string;
  note: string;
  kind: string | null;
  category: string | null;
  /** The version the tab read; null for a row not saved yet. */
  version: number | null;
}

const rowOf = (t: GlossaryTerm): TermRow => ({ canonical: t.canonical, instead: t.synonyms.join(", "), note: t.note ?? "", kind: t.kind, category: t.category, version: t.version });
const synonymsOf = (r: TermRow) => r.instead.split(",").map((s) => s.trim()).filter(Boolean);
const draftOf = (r: TermRow): TermDraft => ({ canonical: r.canonical.trim(), kind: r.kind, category: r.category, synonyms: synonymsOf(r), note: r.note.trim() || null, expectedVersion: r.version });

/** The glossary: read by every member, edited as rows and saved by the owner; the checker switch saves on its own. */
export function useGlossary(projectId: string) {
  const [glossary, setGlossary] = useState<Glossary | null>(null);
  const [rows, setRows] = useState<TermRow[]>([]);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [imported, setImported] = useState<number | null>(null);
  const [attempt, setAttempt] = useState(0);

  const adopt = useCallback((value: Glossary) => {
    setGlossary(value);
    setRows(value.terms.map(rowOf));
  }, []);

  useEffect(() => {
    let cancelled = false;
    getGlossary(projectId).then(
      (value) => {
        if (cancelled) return;
        adopt(value);
        setLoadError(null);
      },
      (err: unknown) => !cancelled && setLoadError(messageOf(err)),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, attempt, adopt]);

  const edit = useCallback((next: TermRow[]) => {
    setRows(next);
    setSaved(false);
    setImported(null);
  }, []);

  const names = rows.map((r) => r.canonical.trim().toLowerCase());
  const valid = rows.every((r, i) => r.canonical.trim() !== "" && names.indexOf(names[i]) === i);
  const unchanged = glossary === null || JSON.stringify(glossary.terms.map(rowOf)) === JSON.stringify(rows);

  async function save() {
    if (!glossary || !valid) return;
    setSaving(true);
    setSaved(false);
    setSaveError(null);
    try {
      const before = glossary.terms.map(rowOf);
      const changed = rows.filter((r) => JSON.stringify(before.find((b) => b.canonical === r.canonical)) !== JSON.stringify(r));
      const removed = before.filter((b) => !rows.some((r) => r.canonical === b.canonical));
      for (const gone of removed) await deleteTerm(projectId, gone.canonical);
      if (changed.length > 0) await upsertTerms(projectId, changed.map(draftOf));
      adopt({ ...(await getGlossary(projectId)) });
      setSaved(true);
    } catch (err) {
      setSaveError(messageOf(err));
    } finally {
      setSaving(false);
    }
  }

  async function toggleChecker(enabled: boolean) {
    if (!glossary) return;
    setSaveError(null);
    try {
      await setWritingChecker(projectId, enabled);
      setGlossary({ ...glossary, writingChecker: enabled });
    } catch (err) {
      setSaveError(messageOf(err));
    }
  }

  /** Terms from a CSV file join the rows by name: a known term takes the file's words and note. */
  async function importCsv(file: File) {
    const drafts = parseGlossaryCsv(await file.text());
    const next = [...rows];
    for (const d of drafts) {
      const at = next.findIndex((r) => r.canonical === d.canonical);
      const row: TermRow = { canonical: d.canonical, instead: d.synonyms.join(", "), note: d.note ?? "", kind: d.kind, category: d.category, version: at >= 0 ? next[at].version : null };
      if (at >= 0) next[at] = row;
      else next.push(row);
    }
    setRows(next);
    setSaved(false);
    setImported(drafts.length);
  }

  return { glossary, rows, loadError, saving, saved, saveError, imported, valid, unchanged, edit, save, toggleChecker, importCsv, cancel: () => glossary && setRows(glossary.terms.map(rowOf)), retry: () => setAttempt((n) => n + 1) };
}
