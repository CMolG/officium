import type { QuotaPoints, QuotaShareMetrics } from "./metrics-types";

/** One line of the plan-quota block: a label and the points of each window it used. */
export interface QuotaRow {
  label: string;
  fiveHour: string;
  sevenDay: string;
}

const points = (value: number) => `${value.toFixed(2)} pts`;
const row = (label: string, p: QuotaPoints): QuotaRow => ({ label, fiveHour: points(p.fiveHour), sevenDay: points(p.sevenDay) });
const used = (p: QuotaPoints) => p.fiveHour > 0 || p.sevenDay > 0;

/**
 * What the period cost in plan quota (card://JAVA-2397), as the API reports it. Null when no reading was ever laid on
 * the period (no agent session reported its quota).
 */
export function quotaRows(quota: QuotaShareMetrics | undefined): QuotaRow[] | null {
  if (!quota || (!used(quota.total) && quota.cardsRead === 0)) return null;
  const rows = [row("Used in the period", quota.total)];
  if (quota.meanPerCard) rows.push(row(`Mean per delivered card (${quota.cardsRead} read)`, quota.meanPerCard));
  if (used(quota.overhead)) rows.push(row("Session overhead", quota.overhead));
  if (used(quota.notRead)) rows.push(row("Not read", quota.notRead));
  return rows;
}
