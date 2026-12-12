"use client";

import { Button, EmptyState, Note, Radio, Text } from "@javadaba/ui";

import { MAX_PROTECTED_ENTRIES } from "../../../lib/configuration/protected-paths";
import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import { useCopy } from "../../../lib/i18n/use-copy";
import { ConfigLoadError } from "../ConfigLoadError";
import { ConfigLoading } from "../ConfigLoading";
import { ConfigPage } from "../ConfigPage";
import { ConfigSection } from "../ConfigSection";
import { ProtectedPathRow } from "./ProtectedPathRow";
import { useProtectedPaths } from "./use-protected-paths";

/**
 * Configuration, Protected paths (JAVA-2159): the perimeter whose crossing holds a card's integration until a person
 * answers. The owner edits and saves; every member reads. Off until the owner turns it on.
 */
export function ProtectedPathsView({ projectId }: { projectId: string }) {
  const { isOwner } = useProjectOwner(projectId);
  const p = useProtectedPaths(projectId);
  const { configuration } = useCopy();
  const t = configuration.protectedPaths;
  const { draft } = p;

  return (
    <ConfigPage title={configuration.sections["protected-paths"]} lede={t.lede}>
      {p.loadError && !p.settings && <ConfigLoadError title={t.loadFailed} detail={p.loadError} onRetry={p.retry} />}
      {!p.settings && !p.loadError && <ConfigLoading label={t.loading} />}
      {p.settings && (
        <ConfigSection title={t.listTitle} hint={t.listHint}>
          <div role="radiogroup" aria-label={t.enabledLabel} className="flex flex-col gap-2">
            <Radio name="protected-paths-enabled" checked={!draft.enabled} disabled={!isOwner} onChange={() => p.edit({ ...draft, enabled: false })}>
              {t.enabledOff}
            </Radio>
            <Radio name="protected-paths-enabled" checked={draft.enabled} disabled={!isOwner} onChange={() => p.edit({ ...draft, enabled: true })}>
              {t.enabledOn}
            </Radio>
          </div>
          {draft.entries.length === 0 && <EmptyState title={t.empty} />}
          <ul className="m-0 flex list-none flex-col gap-3 p-0" aria-label={t.listTitle}>
            {draft.entries.map((entry, i) => (
              <ProtectedPathRow
                key={i}
                n={i}
                entry={entry}
                editable={isOwner}
                onChange={(next) => p.edit({ ...draft, entries: draft.entries.map((e, j) => (j === i ? next : e)) })}
                onRemove={() => p.edit({ ...draft, entries: draft.entries.filter((_, j) => j !== i) })}
              />
            ))}
          </ul>
          {isOwner && (
            <div>
              <Button
                type="button"
                register="ui"
                variant="outline"
                className="min-h-11"
                disabled={draft.entries.length >= MAX_PROTECTED_ENTRIES}
                onClick={() => p.edit({ ...draft, entries: [...draft.entries, { glob: "", reason: "" }] })}
              >
                {t.add}
              </Button>
            </div>
          )}
          <Note tone="neutral">
            <strong>{t.leftOut.lead}</strong> {t.leftOut.body}
          </Note>
          {!p.valid && <Text className="text-sm text-[color:var(--jd-danger)]">{t.invalid}</Text>}
          {!isOwner && (
            <Note tone="neutral">
              <strong>{t.readOnly.lead}</strong> {t.readOnly.body}
            </Note>
          )}
          {p.conflict && (
            <Note tone="warning">
              <strong>{t.conflict.lead}</strong> {t.conflict.body}
            </Note>
          )}
          {p.saveError && (
            <Note tone="danger">
              <strong>{t.saveFailed}</strong> {p.saveError}
            </Note>
          )}
          {p.saved && (
            <Note tone="success" role="status">
              <strong>{t.saved.lead}</strong> {t.saved.body}
            </Note>
          )}
          {isOwner && (
            <div className="flex flex-row gap-2">
              <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={p.unchanged || p.saving} onClick={p.cancel}>
                {t.cancel}
              </Button>
              <Button type="button" register="ui" className="min-h-11" disabled={p.unchanged || p.saving || !p.valid} onClick={() => void p.save()}>
                {p.saving ? t.saving : t.save}
              </Button>
            </div>
          )}
        </ConfigSection>
      )}
    </ConfigPage>
  );
}
