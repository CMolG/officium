"use client";

import { Gauge } from "lucide-react";
import { useCallback, useEffect, useState } from "react";

import { Button, Input, Note, Select, Text } from "@javadaba/ui";

import { useReadOnly, useWritePermission } from "../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../lib/backlog/repository";
import { REJECTION_REASONS } from "../../lib/backlog/rejection";
import type { CardSpendCap, SpendCapAnswer } from "../../lib/backlog/spend-cap-repository";
import type { CardDetail } from "../../lib/backlog/types";
import { SectionHeading } from "./SectionHeading";

const messageOf = (err: unknown) => (err instanceof Error ? err.message : "Couldn't reach the Officium API.");
const REASONS = REJECTION_REASONS.map((r) => ({ value: r.id, label: r.label }));

const money = (value: number, unit: CardSpendCap["unit"]) => (unit === "usd" ? `$${value.toFixed(2)}` : `${value.toFixed(0)}%`);

interface Props {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  onChanged: (next: CardDetail) => void | Promise<void>;
}

/**
 * A card's spend cap (card://JAVA-2157): the cap in force, an override a person sets, and, when the run was stopped at the
 * cap, the spend and the three answers: raise it, plan the card again, or reject it. Hidden while the project's caps are
 * off and nothing stopped the card; with them on it always shows, so a card with no default for its category can be given
 * its first cap here.
 */
export function SpendCapSection({ projectId, repository, detail, onChanged }: Props) {
  const readOnly = useReadOnly();
  const canWrite = useWritePermission();
  const [cap, setCap] = useState<CardSpendCap | null>(null);
  const [enabled, setEnabled] = useState(false);
  const [amount, setAmount] = useState("");
  const [reason, setReason] = useState<string>(REASONS[0].value);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [next, setting] = await Promise.all([repository.getCardSpendCap(projectId, detail.key), repository.getSpendCaps(projectId)]);
      setEnabled(setting.enabled);
      setCap(next);
      setAmount(next.override === null ? "" : String(next.override));
    } catch (err) {
      setError(messageOf(err));
    }
  }, [repository, projectId, detail.key]);

  useEffect(() => void load(), [load]);

  async function run(action: () => Promise<unknown>) {
    if (!canWrite.current) return;
    setBusy(true);
    setError(null);
    try {
      await action();
      await load();
      await onChanged(await repository.getCard(projectId, detail.id));
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  const answer = (kind: SpendCapAnswer) =>
    run(() =>
      repository.answerSpendCap(
        projectId,
        detail.key,
        kind === "raise" ? { answer: kind, cap: Number(amount) } : kind === "reject" ? { answer: kind, reason } : { answer: kind },
      ),
    );

  if (!cap || (!enabled && cap.inForce === null && cap.openStop === null)) {
    return error ? <Note tone="danger">{error}</Note> : null;
  }
  const value = Number(amount);
  const valid = Number.isFinite(value) && value > 0;
  return (
    <section aria-label="Spend cap" data-testid="spend-cap-section" className="flex flex-col gap-3">
      <SectionHeading icon={<Gauge size={16} />}>Spend cap</SectionHeading>
      {cap.inForce !== null && (
        <Text className="text-sm">
          Cap in force: <strong>{money(cap.inForce, cap.unit)}</strong>
          {cap.override === null ? " (the category default)" : " (set on this card)"}
        </Text>
      )}
      {cap.openStop && (
        <Note tone="warning" data-testid="spend-cap-stop">
          The run stopped at {money(cap.openStop.spent, cap.unit)} of {money(cap.openStop.cap, cap.unit)}.{" "}
          {readOnly ? "An editor must respond before work can resume." : "Nothing resumes this card until you answer."}
        </Note>
      )}
      {!readOnly && <>
        <div className="flex flex-row flex-wrap items-center gap-2">
          <Input aria-label="Card spend cap" inputMode="decimal" value={amount} placeholder="Cap" className="w-32"
            onChange={(e) => setAmount(e.target.value)} />
          {cap.openStop ? (
            <Button type="button" register="ui" className="min-h-11" disabled={busy || !valid || value <= cap.openStop.spent}
              onClick={() => void answer("raise")}>
              Raise the cap and resume
            </Button>
          ) : (
            <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={busy || !valid}
              onClick={() => void run(() => repository.setCardSpendCap(projectId, detail.key, value))}>
              Set the cap
            </Button>
          )}
        </div>
        {cap.openStop && (
          <div className="flex flex-row flex-wrap items-center gap-2">
            <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={busy} onClick={() => void answer("replan")}>
              Plan it again
            </Button>
            <Select aria-label="Rejection reason" value={reason} onChange={setReason} options={REASONS} className="w-full sm:w-48" />
            <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={busy} onClick={() => void answer("reject")}>
              Reject the card
            </Button>
          </div>
        )}
      </>}
      {error && <Note tone="danger">{error}</Note>}
    </section>
  );
}
