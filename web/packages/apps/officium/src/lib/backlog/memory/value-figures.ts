import type { ProviderFigures, ValueBreakdown, ValueFigures, ValueLine } from "../value-types";

/** One agent session's usage in the memory twin's seeded months (the API's `CardTimeEntry`, reduced to what a
 *  value figure reads). A priced model has a USD value; an unpriced one is counted, never valued. */
export interface UsageRow {
  provider: string;
  cardId: string;
  category: string;
  phase: string;
  model: string;
  hours: number;
  attended?: boolean;
  tokens: number;
  /** API-list value of the tokens, or null for a model with no price row. */
  apiValue: number | null;
}

const EMPTY: ValueFigures = {
  delivered: 0, imputed: 0, agentHours: 0, classifiedHours: 0, unattendedHours: 0, tokens: 0, apiValue: 0,
  unpricedRows: 0, unpricedModels: [], costPerDeliveredCard: null, valuePerDollar: null, byProvider: [],
};

const sum = (rows: readonly UsageRow[], pick: (row: UsageRow) => number) => rows.reduce((total, row) => total + pick(row), 0);
const cardsOf = (rows: readonly UsageRow[]) => new Set(rows.map((row) => row.cardId)).size;

/** The API's per-provider line: the fee is that provider's own price divided by its own cards; no price, no ratios. */
function providerLine(provider: string, rows: readonly UsageRow[], fee: number): ProviderFigures {
  const delivered = cardsOf(rows);
  const apiValue = sum(rows, (r) => r.apiValue ?? 0);
  const priced = fee > 0;
  return {
    provider,
    delivered,
    hours: sum(rows, (r) => r.hours),
    tokens: sum(rows, (r) => r.tokens),
    apiValue,
    unpricedRows: rows.filter((r) => r.apiValue === null).length,
    fee,
    costPerDeliveredCard: priced && delivered > 0 ? fee / delivered : null,
    valuePerDollar: priced ? apiValue / fee : null,
  };
}

/** The API's `ValueFigures.of` over a month of usage and the reader's price per provider. The month's total carries a
 *  ratio only when one provider has rows: two providers never mix into one cost per card (card://JAVA-2230). */
export function valueFiguresIn(rows: readonly UsageRow[], prices: Record<string, number>): ValueFigures {
  if (rows.length === 0) return { ...EMPTY };
  const providers = [...new Set(rows.map((r) => r.provider))].sort();
  const byProvider = providers.map((p) => providerLine(p, rows.filter((r) => r.provider === p), prices[p] ?? 0));
  const only = byProvider.length === 1 ? byProvider[0] : null;
  return {
    ...EMPTY,
    delivered: cardsOf(rows),
    agentHours: sum(rows, (r) => r.hours),
    classifiedHours: sum(rows, (r) => r.attended === undefined ? 0 : r.hours),
    unattendedHours: sum(rows, (r) => r.attended === false ? r.hours : 0),
    tokens: sum(rows, (r) => r.tokens),
    apiValue: sum(rows, (r) => r.apiValue ?? 0),
    unpricedRows: rows.filter((r) => r.apiValue === null).length,
    unpricedModels: [...new Set(rows.filter((r) => r.apiValue === null).map((r) => r.model))].sort(),
    costPerDeliveredCard: only?.costPerDeliveredCard ?? null,
    valuePerDollar: only?.valuePerDollar ?? null,
    byProvider,
  };
}

const lines = (rows: readonly UsageRow[], keyOf: (row: UsageRow) => string): ValueLine[] => {
  const keys = [...new Set(rows.map(keyOf))];
  return keys
    .map((key) => {
      const own = rows.filter((r) => keyOf(r) === key);
      return { key, hours: sum(own, (r) => r.hours), apiValue: sum(own, (r) => r.apiValue ?? 0) };
    })
    .sort((a, b) => b.apiValue - a.apiValue || b.hours - a.hours);
};

export function breakdownIn(rows: readonly UsageRow[]): ValueBreakdown {
  return {
    byCategory: lines(rows, (r) => r.category),
    byPhase: lines(rows, (r) => r.phase),
    byModel: lines(rows, (r) => r.model),
    byProvider: lines(rows, (r) => r.provider),
  };
}

const row = (
  provider: string, cardId: string, model: string, hours: number, tokens: number, apiValue: number | null, attended?: boolean,
): UsageRow => ({ provider, cardId, category: "feature", phase: "action", model, hours, tokens, apiValue, attended });

/** The twin's seeded usage is in non-overlapping spans. Last month ran Claude Code and a local model, the
 *  month before ran Claude Code alone. The current month stays empty, as before. */
export const SEEDED_USAGE: Record<number, UsageRow[]> = {
  1: [
    row("claude-code", "C-1", "claude-sonnet-5-5", 4, 900_000, 30, false),
    row("claude-code", "C-2", "claude-sonnet-5-5", 2, 400_000, 14, true),
    row("local", "C-2", "gpt-oss:20b", 3, 600_000, null),
    row("local", "C-3", "gpt-oss:20b", 5, 800_000, null),
  ],
  2: [row("claude-code", "C-1", "claude-sonnet-5-5", 3, 500_000, 20, true)],
};
