"use client";

import { Button, EmptyState, Note, Text } from "@javadaba/ui";
import { Link } from "@javadaba/ui/navigation";

import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import { useCopy } from "../../../lib/i18n/use-copy";
import { ConfigLoadError } from "../ConfigLoadError";
import { ConfigLoading } from "../ConfigLoading";
import { ConfigPage } from "../ConfigPage";
import { ConfigSection } from "../ConfigSection";
import { useWakeReasons } from "./use-wake-reasons";
import { WakeReasonRow } from "./WakeReasonRow";

/**
 * Configuration, Wake reasons (JAVA-1831): the project's ordered closed list of reasons an agent's human card must name,
 * with how many open cards name each. The owner edits and saves; every member reads. Empty means the check is off.
 */
export function WakeReasonsView({ projectId }: { projectId: string }) {
  const { isOwner } = useProjectOwner(projectId);
  const w = useWakeReasons(projectId);
  const { configuration } = useCopy();
  const t = configuration.wakeReasons;
  const { draft } = w;
  const move = (i: number, by: -1 | 1) => {
    const next = [...draft];
    [next[i], next[i + by]] = [next[i + by], next[i]];
    w.edit(next);
  };

  return (
    <ConfigPage title={configuration.sections["wake-reasons"]} lede={t.lede}>
      {w.loadError && !w.settings && <ConfigLoadError title={t.loadFailed} detail={w.loadError} onRetry={w.retry} />}
      {!w.settings && !w.loadError && <ConfigLoading label={t.loading} />}
      {w.settings && (
        <ConfigSection title={t.listTitle} hint={t.listHint}>
          {draft.length === 0 && <EmptyState title={t.empty} />}
          <ul className="m-0 flex list-none flex-col gap-3 p-0" aria-label={t.listTitle}>
            {draft.map((reason, i) => (
              <WakeReasonRow
                key={i}
                n={i}
                reason={reason}
                openCards={w.settings?.reasons.find((r) => r.id === reason.id)?.openCards ?? 0}
                editable={isOwner}
                first={i === 0}
                last={i === draft.length - 1}
                onChange={(next) => w.edit(draft.map((r, j) => (j === i ? next : r)))}
                onMove={(by) => move(i, by)}
                onRemove={() => w.edit(draft.filter((_, j) => j !== i))}
              />
            ))}
          </ul>
          {isOwner && (
            <div>
              <Button type="button" register="ui" variant="outline" className="min-h-11" onClick={() => w.edit([...draft, { id: "", name: "", hint: "" }])}>
                {t.add}
              </Button>
            </div>
          )}
          {w.settings.unnamed.length > 0 && (
            <Note tone="neutral" data-testid="wake-unnamed">
              <strong>{t.unnamed.lead}</strong>{" "}
              {w.settings.unnamed.map((key, i) => (
                <span key={key}>
                  {i > 0 && ", "}
                  <Link href={`/app/p/${projectId}/${key}`} className="underline">
                    {key}
                  </Link>
                </span>
              ))}
              . {t.unnamed.body}
            </Note>
          )}
          {!w.valid && <Text className="text-sm text-[color:var(--jd-danger)]">{t.invalid}</Text>}
          {!isOwner && (
            <Note tone="neutral">
              <strong>{t.readOnly.lead}</strong> {t.readOnly.body}
            </Note>
          )}
          {w.conflict && (
            <Note tone="warning">
              <strong>{t.conflict.lead}</strong> {t.conflict.body}
            </Note>
          )}
          {w.saveError && (
            <Note tone="danger">
              <strong>{t.saveFailed}</strong> {w.saveError}
            </Note>
          )}
          {w.saved && (
            <Note tone="success" role="status">
              <strong>{t.saved.lead}</strong> {t.saved.body}
            </Note>
          )}
          {isOwner && (
            <div className="flex flex-row gap-2">
              <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={w.unchanged || w.saving} onClick={w.cancel}>
                {t.cancel}
              </Button>
              <Button type="button" register="ui" className="min-h-11" disabled={w.unchanged || w.saving || !w.valid} onClick={() => void w.save()}>
                {w.saving ? t.saving : t.save}
              </Button>
            </div>
          )}
        </ConfigSection>
      )}
    </ConfigPage>
  );
}
