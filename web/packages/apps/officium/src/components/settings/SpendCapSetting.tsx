"use client";

import { useEffect, useMemo, useState } from "react";

import { Button, Input, Note, Radio } from "@javadaba/ui";

import { getBacklogRepository } from "../../lib/backlog/get-repository";
import type { SpendCapSetting as Setting, SpendCapUnit } from "../../lib/backlog/spend-cap-repository";
import { isConflict } from "../../lib/backlog/types";
import { ConfigSection } from "../configuration/ConfigSection";

const CATEGORIES = ["feature", "bug", "enhancement", "refactor", "infrastructure", "spike", "testing", "documentation"];
const messageOf = (err: unknown) => (err instanceof Error ? err.message : "Couldn't reach the Officium API.");

/**
 * The project's spend caps (card://JAVA-2157), off by default: a cap per category an agent run stops at, in
 * API-equivalent dollars or in percent of the plan's quota. The owner saves; everyone reads.
 */
export function SpendCapSetting({ projectId, isOwner }: { projectId: string; isOwner: boolean }) {
  const repository = useMemo(() => getBacklogRepository(), []);
  const [setting, setSetting] = useState<Setting | null>(null);
  const [enabled, setEnabled] = useState(false);
  const [unit, setUnit] = useState<SpendCapUnit>("usd");
  const [quota, setQuota] = useState("");
  const [defaults, setDefaults] = useState<Record<string, string>>({});
  const [note, setNote] = useState<{ tone: "success" | "warning" | "danger"; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const adopt = (value: Setting) => {
    setSetting(value);
    setEnabled(value.enabled);
    setUnit(value.unit);
    setQuota(value.quotaUsd === null ? "" : String(value.quotaUsd));
    setDefaults(Object.fromEntries(Object.entries(value.defaults).map(([k, v]) => [k, String(v)])));
  };

  useEffect(() => {
    let cancelled = false;
    repository.getSpendCaps(projectId).then(
      (value) => !cancelled && adopt(value),
      (err: unknown) => !cancelled && setNote({ tone: "danger", text: messageOf(err) }),
    );
    return () => {
      cancelled = true;
    };
  }, [repository, projectId]);

  async function save() {
    if (!setting) return;
    setBusy(true);
    setNote(null);
    const amounts = Object.fromEntries(
      Object.entries(defaults).map(([k, v]) => [k, Number(v)] as const).filter(([, v]) => Number.isFinite(v) && v > 0),
    );
    try {
      const result = await repository.setSpendCaps(projectId, {
        expectedVersion: setting.version, enabled, unit, quotaUsd: quota === "" ? null : Number(quota), defaults: amounts,
      });
      if (isConflict(result)) {
        adopt(result.current);
        setNote({ tone: "warning", text: "The spend caps changed since you loaded them. The current values are shown." });
      } else {
        adopt(result);
        setNote({ tone: "success", text: enabled ? "Spend caps are on." : "Spend caps are off." });
      }
    } catch (err) {
      setNote({ tone: "danger", text: messageOf(err) });
    } finally {
      setBusy(false);
    }
  }

  if (!setting) return note ? <Note tone="danger">{note.text}</Note> : null;
  return (
    <div data-testid="spend-caps">
      <ConfigSection title="Spend caps" label="Spend caps" hint="Stop an agent run that passes its card's cap, and ask a person.">
        <fieldset aria-label="Spend caps" className="flex flex-col gap-3" disabled={!isOwner || busy}>
          <Radio name="spend-caps-on" checked={!enabled} onChange={() => setEnabled(false)} description="No run is ever stopped for its cost.">
            Off
          </Radio>
          <Radio name="spend-caps-on" checked={enabled} onChange={() => setEnabled(true)}
            description="A run stops at the next tool call once its card's spend passes the cap.">
            On
          </Radio>
          {enabled && (
            <>
              <Radio name="spend-caps-unit" checked={unit === "usd"} onChange={() => setUnit("usd")} description="Caps are API-equivalent dollars.">
                Dollars
              </Radio>
              <Radio name="spend-caps-unit" checked={unit === "quota-share"} onChange={() => setUnit("quota-share")}
                description="Caps are percent of one plan period's value, which you declare below.">
                Share of the plan
              </Radio>
              {unit === "quota-share" && (
                <Input aria-label="Value of one plan period in dollars" inputMode="decimal" value={quota} placeholder="Plan period value ($)"
                  onChange={(e) => setQuota(e.target.value)} />
              )}
              <div className="flex flex-col gap-2">
                {CATEGORIES.map((category) => (
                  <label key={category} className="flex flex-row items-center gap-3 text-sm">
                    <span className="w-32">{category}</span>
                    <Input aria-label={`Default cap for ${category}`} inputMode="decimal" value={defaults[category] ?? ""} placeholder="No cap"
                      className="w-32" onChange={(e) => setDefaults({ ...defaults, [category]: e.target.value })} />
                  </label>
                ))}
              </div>
            </>
          )}
        </fieldset>
        {!isOwner && <Note tone="neutral">Only the project's owner changes the spend caps.</Note>}
        {note && <Note tone={note.tone} role="status">{note.text}</Note>}
        {isOwner && (
          <div>
            <Button type="button" register="ui" className="min-h-11" disabled={busy} onClick={() => void save()}>
              {busy ? "Saving" : "Save"}
            </Button>
          </div>
        )}
      </ConfigSection>
    </div>
  );
}
