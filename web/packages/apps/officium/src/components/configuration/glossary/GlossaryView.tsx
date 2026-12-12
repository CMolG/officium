"use client";

import { Button, EmptyState, Note, Switch, Text } from "@javadaba/ui";
import { useRef } from "react";

import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import { useCopy } from "../../../lib/i18n/use-copy";
import { ConfigLoadError } from "../ConfigLoadError";
import { ConfigLoading } from "../ConfigLoading";
import { ConfigPage } from "../ConfigPage";
import { ConfigSection } from "../ConfigSection";
import { GlossaryRow } from "./GlossaryRow";
import { useGlossary } from "./use-glossary";

const CHECKER_LABEL = "glossary-checker-label";

/**
 * Configuration, Glossary (JAVA-1830): the project's terms (one name per concept) and the switch of the writing checker
 * that reads them. The owner edits and saves; every member reads. The checker is off until an owner turns it on.
 */
export function GlossaryView({ projectId }: { projectId: string }) {
  const { isOwner } = useProjectOwner(projectId);
  const g = useGlossary(projectId);
  const file = useRef<HTMLInputElement>(null);
  const { configuration } = useCopy();
  const t = configuration.glossary;

  return (
    <ConfigPage title={configuration.sections.glossary} lede={t.lede}>
      {g.loadError && !g.glossary && <ConfigLoadError title={t.loadFailed} detail={g.loadError} onRetry={g.retry} />}
      {!g.glossary && !g.loadError && <ConfigLoading label={t.loading} />}
      {g.glossary && (
        <>
          <ConfigSection title={t.checkerTitle} hint={t.checkerHint}>
            <div className="flex flex-row items-center justify-between gap-3">
              <Text id={CHECKER_LABEL}>{t.checkerLabel}</Text>
              <Switch checked={g.glossary.writingChecker} disabled={!isOwner} onCheckedChange={(on) => void g.toggleChecker(on)} aria-labelledby={CHECKER_LABEL} />
            </div>
          </ConfigSection>
          <ConfigSection title={t.termsTitle} hint={t.termsHint}>
            {g.rows.length === 0 && (
              <EmptyState title={t.empty}>
                <span>{t.emptyBody}</span>
              </EmptyState>
            )}
            <ul className="m-0 flex list-none flex-col gap-3 p-0" aria-label={t.termsTitle}>
              {g.rows.map((row, i) => (
                <GlossaryRow
                  key={i}
                  n={i}
                  row={row}
                  editable={isOwner}
                  onChange={(next) => g.edit(g.rows.map((r, j) => (j === i ? next : r)))}
                  onRemove={() => g.edit(g.rows.filter((_, j) => j !== i))}
                />
              ))}
            </ul>
            {isOwner && (
              <div className="flex flex-row flex-wrap gap-2">
                <Button type="button" register="ui" variant="outline" className="min-h-11" onClick={() => g.edit([...g.rows, { canonical: "", instead: "", note: "", kind: null, category: null, version: null }])}>
                  {t.add}
                </Button>
                <Button type="button" register="ui" variant="outline" className="min-h-11" onClick={() => file.current?.click()}>
                  {t.importCsv}
                </Button>
                <input ref={file} type="file" accept=".csv,text/csv" hidden data-testid="glossary-csv" onChange={(e) => e.target.files?.[0] && void g.importCsv(e.target.files[0])} />
              </div>
            )}
            {g.imported !== null && (
              <Note tone="neutral" role="status">
                {t.imported(g.imported)}
              </Note>
            )}
            {!g.valid && <Text className="text-sm text-[color:var(--jd-danger)]">{t.invalid}</Text>}
            {!isOwner && (
              <Note tone="neutral">
                <strong>{t.readOnly.lead}</strong> {t.readOnly.body}
              </Note>
            )}
            {g.saveError && (
              <Note tone="danger">
                <strong>{t.saveFailed}</strong> {g.saveError}
              </Note>
            )}
            {g.saved && (
              <Note tone="success" role="status">
                <strong>{t.saved.lead}</strong> {t.saved.body}
              </Note>
            )}
            {isOwner && (
              <div className="flex flex-row gap-2">
                <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={g.unchanged || g.saving} onClick={g.cancel}>
                  {t.cancel}
                </Button>
                <Button type="button" register="ui" className="min-h-11" disabled={g.unchanged || g.saving || !g.valid} onClick={() => void g.save()}>
                  {g.saving ? t.saving : t.save}
                </Button>
              </div>
            )}
          </ConfigSection>
        </>
      )}
    </ConfigPage>
  );
}
