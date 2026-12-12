import { useCallback, useEffect, useRef, useState } from "react";
import type { ComponentProps } from "react";
import { isHidden, onVisibilityChange } from "@javadaba/sdk/platform";
import { Button, Note, Text } from "@javadaba/ui";
import { clearAway, loadAway, loadAwaySummary, loadLeavingNext, setAway } from "../../lib/backlog/away";
import type { AwayStatus, AwaySummary, Leaving } from "../../lib/backlog/away";
import { AwayPanel } from "./AwayPanel";
import { HomeFigures } from "./HomeFigures";
import { LeavingNext } from "./LeavingNext";

export function HomeTop(props: ComponentProps<typeof HomeFigures>) {
  const [status, setStatus] = useState<AwayStatus | null>(null);
  const [summary, setSummary] = useState<AwaySummary | null>(null);
  const [leaving, setLeaving] = useState<Leaving[] | null>(null);
  const [awayError, setAwayError] = useState<string | null>(null);
  const [leavingError, setLeavingError] = useState(false);
  const [saving, setSaving] = useState(false);
  const summaryRead = useRef<Promise<void> | null>(null);

  const readSummary = useCallback(() => {
    summaryRead.current ??= loadAwaySummary().then((note) => {
      if (note) setSummary(note);
    }).finally(() => { summaryRead.current = null; });
    return summaryRead.current;
  }, []);

  const refreshAway = useCallback(async () => {
    setAwayError(null);
    try {
      const current = await loadAway();
      setStatus(current);
      if (!current.until) await readSummary();
    } catch {
      setAwayError("Couldn't load your away details.");
    }
  }, [readSummary]);

  const refreshLeaving = useCallback(async () => {
    setLeavingError(false);
    try {
      setLeaving(await loadLeavingNext());
    } catch {
      setLeavingError(true);
    }
  }, []);

  useEffect(() => { void refreshAway(); }, [refreshAway]);
  useEffect(() => { void refreshLeaving(); }, [refreshLeaving]);

  const expires = status?.until ? Date.parse(status.until) : null;
  useEffect(() => {
    if (expires === null) return;
    let timer: ReturnType<typeof setTimeout>;
    const check = () => {
      clearTimeout(timer);
      if (isHidden()) return;
      const remaining = expires - Date.now();
      if (remaining <= 0) void refreshAway();
      else timer = setTimeout(check, Math.min(remaining, 86_400_000));
    };
    check();
    const unsubscribe = onVisibilityChange(check);
    return () => { clearTimeout(timer); unsubscribe(); };
  }, [expires, refreshAway]);

  async function change(action: () => Promise<AwayStatus>, error: string) {
    setSaving(true);
    setAwayError(null);
    try {
      const next = await action();
      setStatus(next);
      setSummary(null);
      if (!next.until) readSummary().catch(() => setAwayError("Couldn't load your return note."));
    } catch {
      setAwayError(error);
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      {status && (
        <AwayPanel
          status={status}
          summary={summary}
          saving={saving}
          onSet={(until) => void change(() => setAway(until), "Couldn't set your away date. Check the date and try again.")}
          onClear={() => void change(clearAway, "Couldn't end your away period. Try again.")}
          onDismissSummary={() => setSummary(null)}
        />
      )}
      {!status && !awayError && <Text role="status">Loading your away status…</Text>}
      {awayError && (
        <Note tone="neutral">
          <div className="flex flex-row flex-wrap items-center gap-2">
            <Text role="alert">{awayError}</Text>
            <Button className="min-h-11" onClick={() => void refreshAway()}>Reload away status</Button>
          </div>
        </Note>
      )}
      <HomeFigures {...props} />
      {leaving && <LeavingNext items={leaving} />}
      {!leaving && !leavingError && <Text role="status">Loading upcoming sprint ends…</Text>}
      {leavingError && (
        <div className="flex flex-row flex-wrap items-center gap-2">
          <Text role="alert">Couldn't load upcoming sprint ends.</Text>
          <Button className="min-h-11" onClick={() => void refreshLeaving()}>Reload sprint ends</Button>
        </div>
      )}
    </>
  );
}
