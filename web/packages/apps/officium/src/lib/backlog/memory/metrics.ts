import { productProgressIn } from "./product-progress";
import { profilesIn } from "./profile-metrics";
import type {
  Actor,
  Card,
  Category,
  CategoryMetric,
  ContributionMetric,
  LongestOpenCard,
  Metrics,
  RejectedMetrics,
  TimeEntry,
  TokenCounts,
} from "../types";
import type { QuotaShareMetrics } from "../metrics-types";
import type { Subscription, ValueView } from "../value-types";
import { todayISO } from "../format";
import { shiftMonth } from "../value-format";
import { isFinished } from "../link-lists";
import { isClosed } from "../status-config";
import { isDelivered, needsPerson, now } from "./rules";
import type { AwaySummary } from "../away";
import { MemoryCardTime } from "./card-time";
import { reviewReturnsIn } from "./review-return-metrics";
import { tokenCoverageIn } from "./token-coverage";
import { SEEDED_USAGE, breakdownIn, valueFiguresIn } from "./value-figures";

/**
 * How the cards flowed, read from their transitions (the API's `DeliveryFlow`): the FIRST time each
 * reached review/deploy/done -- transitions are appended in order, so the first match per card is
 * chronologically first -- and when each last entered the status it is in now. A rejection cancels
 * the card's delivery and start (card://JAVA-1415).
 */
function flowOf(transitions: readonly { cardId: string; status: Card["status"]; at: string; actor: Actor }[], byId: Map<string, Card>) {
  const firstDelivered = new Map<string, { at: string; actor: Actor }>();
  const firstDoing = new Map<string, string>();
  const firstReviewOrLater = new Map<string, string>();
  const lastEnteredCurrentStatus = new Map<string, string>();
  for (const t of transitions) {
    const card = byId.get(t.cardId);
    if (!card) continue;
    if (t.status === "rejected") {
      firstDelivered.delete(t.cardId);
      firstDoing.delete(t.cardId);
      firstReviewOrLater.delete(t.cardId);
    }
    if (isDelivered(t.status) && !firstDelivered.has(t.cardId)) firstDelivered.set(t.cardId, { at: t.at, actor: t.actor });
    if (t.status === "doing" && !firstDoing.has(t.cardId)) firstDoing.set(t.cardId, t.at);
    if (isDelivered(t.status) && !firstReviewOrLater.has(t.cardId)) firstReviewOrLater.set(t.cardId, t.at);
    if (t.status !== card.status) lastEnteredCurrentStatus.delete(t.cardId);
    else if (!lastEnteredCurrentStatus.has(t.cardId)) lastEnteredCurrentStatus.set(t.cardId, t.at);
  }
  return { firstDelivered, firstDoing, firstReviewOrLater, lastEnteredCurrentStatus };
}

/** The API's `RejectionTally`: the period's rejected cards by reason and by category, most first. */
function rejectedIn(rejected: Card[]): RejectedMetrics {
  const count = <K,>(keyOf: (card: Card) => K) => {
    const counts = new Map<K, number>();
    for (const card of rejected) counts.set(keyOf(card), (counts.get(keyOf(card)) ?? 0) + 1);
    return [...counts.entries()].sort((a, b) => b[1] - a[1]);
  };
  return {
    total: rejected.length,
    byReason: count((c) => c.rejection?.reason ?? "other").map(([reason, n]) => ({ reason, count: n })),
    byCategory: count((c) => c.category).map(([category, n]) => ({ category, count: n })),
  };
}


/** The one sample project whose earlier months carry seeded usage (card://JAVA-2230); every other month is empty. */
const SEEDED_PROJECT = "proj-storefront";
const SEEDED_QUOTA_DATE = "2026-07-08";
const SEEDED_QUOTA_POINTS = { fiveHour: 4.25, sevenDay: 0.04 };
const ZERO_QUOTA_POINTS = { fiveHour: 0, sevenDay: 0 };

function sampleQuota(
  projectId: string, timeEntries: TimeEntry[], deliveredIds: string[], cards: Map<string, Card>,
): QuotaShareMetrics {
  // The reading covers OFF-106's seeded session only, including when a sprint filters that card out.
  const hasReading = projectId === SEEDED_PROJECT && timeEntries.some((entry) =>
    entry.source === "agentSession" && entry.date === SEEDED_QUOTA_DATE && cards.get(entry.cardId)?.key === "OFF-106");
  const shares = deliveredIds.flatMap((id) => {
    const card = cards.get(id);
    return card ? [{ key: card.key, points: hasReading && card.key === "OFF-106" ? SEEDED_QUOTA_POINTS : null }] : [];
  });
  const cardsRead = shares.filter((card) => card.points !== null).length;
  return {
    cards: shares, cardsRead, meanPerCard: cardsRead ? SEEDED_QUOTA_POINTS : null,
    total: hasReading ? SEEDED_QUOTA_POINTS : ZERO_QUOTA_POINTS,
    overhead: ZERO_QUOTA_POINTS, notRead: ZERO_QUOTA_POINTS,
  };
}

/** Whole months between `month` and the current one, so the seeded months follow the calendar. */
const monthsBack = (month: string): number => {
  const [y, m] = month.split("-").map(Number);
  const [cy, cm] = todayISO().slice(0, 7).split("-").map(Number);
  return (cy - y) * 12 + (cm - m);
};

function contributionsIn(deliveredEntries: [string, { actor: Actor }][], entries: TimeEntry[]): ContributionMetric[] {
  const contributionsByWho = new Map<string, ContributionMetric>();
  const bump = (who: string, kind: "person" | "agent", delta: { delivered?: number; hours?: number }) => {
    const entry = contributionsByWho.get(who) ?? { who, kind, delivered: 0, hours: 0 };
    entry.delivered += delta.delivered ?? 0;
    entry.hours += delta.hours ?? 0;
    contributionsByWho.set(who, entry);
  };
  for (const [, v] of deliveredEntries) bump(v.actor.name, v.actor.kind, { delivered: 1 });
  for (const entry of entries) bump(entry.who, entry.source === "manual" ? "person" : "agent", { hours: entry.hours });
  return [...contributionsByWho.values()].sort((a, b) => b.delivered - a.delivered || b.hours - a.hours);
}

export class MemoryMetrics extends MemoryCardTime {
  private prices: Record<string, number> = {};

  summarizeAway(since: string, until: string): AwaySummary {
    const during = (at?: string) => at !== undefined && at >= since && at < until;
    const summary = { delivered: 0, deliveredByAgents: 0, waitingOnYou: 0, waitingForReview: 0 };
    for (const { project, cards, transitions } of this.records.values()) {
      if (project.archivedAt) continue;
      const { firstDelivered, lastEnteredCurrentStatus } = flowOf(transitions, cards);
      for (const delivery of firstDelivered.values()) {
        if (!during(delivery.at)) continue;
        summary.delivered++;
        if (delivery.actor.kind === "agent") summary.deliveredByAgents++;
      }
      const waiting = new Set<string>();
      for (const card of cards.values()) {
        if (card.status === "review" && during(lastEnteredCurrentStatus.get(card.id))) summary.waitingForReview++;
        if (card.executor === "human" && needsPerson(card.status) && during(card.createdAt)) waiting.add(card.id);
      }
      for (const request of this.requests.list(project.id)) {
        if (request.status === "open" && during(request.createdAt)) waiting.add(request.cardId);
      }
      summary.waitingOnYou += waiting.size;
    }
    return summary;
  }

  async getValue(projectId: string, month: string): Promise<ValueView> {
    this.requireRecord(projectId);
    const rowsOf = (m: string) => (projectId === SEEDED_PROJECT ? SEEDED_USAGE[monthsBack(m)] ?? [] : []);
    return {
      month,
      current: valueFiguresIn(rowsOf(month), this.prices),
      previous: valueFiguresIn(rowsOf(shiftMonth(month, -1)), this.prices),
      breakdown: breakdownIn(rowsOf(month)),
    };
  }

  async getSubscription(): Promise<Subscription> {
    return this.subscription();
  }

  async setSubscription(monthlyUsd: number, provider = "claude-code"): Promise<Subscription> {
    this.prices = { ...this.prices, [provider]: monthlyUsd };
    return this.subscription();
  }

  private subscription(): Subscription {
    return { monthlyUsd: this.prices["claude-code"] ?? null, prices: { ...this.prices } };
  }

  async getMetrics(projectId: string, query: { from: string; to: string } | { sprintId: string }): Promise<Metrics> {
    await this.holds.get("getMetrics")?.promise;
    this.count("getMetrics");
    const record = this.requireRecord(projectId);
    let from: string;
    let to: string;
    let sprintId: string | null = null;
    if ("sprintId" in query) {
      const sprint = this.requireSprint(record, query.sprintId);
      sprintId = sprint.id;
      from = (sprint.startedAt ?? sprint.createdAt).slice(0, 10);
      to = (sprint.closedAt ?? now()).slice(0, 10);
    } else {
      from = query.from;
      to = query.to;
    }
    const fromAt = `${from}T00:00:00.000Z`;
    const toAt = `${to}T23:59:59.999Z`;
    const inRange = (at: string) => at >= fromAt && at <= toAt;

    const cards = [...record.cards.values()].filter((c) => sprintId === null || c.sprintId === sprintId);
    const cardIds = new Set(cards.map((c) => c.id));
    const byId = new Map(cards.map((c) => [c.id, c]));

    const { firstDelivered, firstDoing, firstReviewOrLater, lastEnteredCurrentStatus } = flowOf(record.transitions, byId);

    const deliveredEntries = [...firstDelivered.entries()].filter(([, v]) => inRange(v.at));

    const relevantTimeEntries = [...record.details.entries()]
      .filter(([cardId]) => cardIds.has(cardId))
      .flatMap(([, detail]) => detail.timeEntries)
      .filter((e) => e.date >= from && e.date <= to);
    const total = relevantTimeEntries.reduce((sum, e) => sum + e.hours, 0);
    const manual = relevantTimeEntries.filter((e) => e.source === "manual").reduce((sum, e) => sum + e.hours, 0);
    const refine = relevantTimeEntries.filter((e) => e.concept === "refine").reduce((sum, e) => sum + e.hours, 0);
    const test = relevantTimeEntries.filter((e) => e.concept === "test").reduce((sum, e) => sum + e.hours, 0);
    const byModel = new Map<string, TokenCounts>();
    for (const e of relevantTimeEntries) {
      if (e.tokensOut === null) continue;
      const counts = byModel.get(e.model ?? "unknown") ?? { tokensIn: 0, cachedTokensIn: 0, reasoningTokens: 0, tokensOut: 0 };
      counts.tokensIn += e.tokensIn ?? 0;
      counts.cachedTokensIn += e.cachedTokensIn ?? 0;
      counts.reasoningTokens += e.reasoningTokens ?? 0;
      counts.tokensOut += e.tokensOut;
      byModel.set(e.model ?? "unknown", counts);
    }
    const models = [...byModel.entries()]
      .map(([model, counts]) => ({ model, ...counts }))
      .sort((a, b) => b.tokensOut - a.tokensOut);
    const sumOf = (field: keyof TokenCounts) => models.reduce((sum, m) => sum + m[field], 0);
    const deliveredIds = deliveredEntries.map(([cardId]) => cardId);
    const coverage = tokenCoverageIn(
      deliveredIds,
      (cardId) => record.details.get(cardId)?.timeEntries ?? [],
      relevantTimeEntries,
    );

    const categories = new Map<Category | null, Card[]>();
    for (const card of cards) categories.set(card.category, [...(categories.get(card.category) ?? []), card]);
    const byCategory: CategoryMetric[] = [...categories.entries()].map(([category, group]) => {
      const deliveredInGroup = group.filter((c) => {
        const d = firstDelivered.get(c.id);
        return d && inRange(d.at);
      }).length;
      const cycles = group.flatMap((c) => {
        const doing = firstDoing.get(c.id);
        const later = firstReviewOrLater.get(c.id);
        if (!doing || !later || later < doing) return [];
        return [(Date.parse(later) - Date.parse(doing)) / 3_600_000];
      });
      const logged = group.flatMap((c) => {
        const entries = record.details.get(c.id)?.timeEntries ?? [];
        return entries.length ? [entries.reduce((sum, e) => sum + e.hours, 0)] : [];
      });
      const mean = (values: number[]) => (values.length ? values.reduce((s, v) => s + v, 0) / values.length : null);
      return { category, delivered: deliveredInGroup, meanCycleHours: mean(cycles), meanLoggedHours: mean(logged) };
    });

    const nowMs = Date.now();
    const longestOpen: LongestOpenCard[] = cards
      .filter((c) => !isFinished(c.status) && !isClosed(c.status))
      .sort((a, b) => a.createdAt.localeCompare(b.createdAt))
      .slice(0, 10)
      .map((c) => ({
        key: c.key,
        title: c.title,
        status: c.status,
        category: c.category,
        ageHours: (nowMs - Date.parse(c.createdAt)) / 3_600_000,
        inStatusHours: (nowMs - Date.parse(lastEnteredCurrentStatus.get(c.id) ?? c.createdAt)) / 3_600_000,
      }));

    return {
      period: { from, to, sprintId },
      delivered: deliveredEntries.length,
      productProgress: productProgressIn(
        cards.filter((card) => card.status === "done" && inRange(lastEnteredCurrentStatus.get(card.id) ?? "")),
        (id) => record.details.get(id)?.timeEntries ?? [],
      ),
      hours: { total, imputed: total - manual, manual, refine, test, work: total - refine - test },
      tokens: {
        tokensIn: sumOf("tokensIn"),
        cachedTokensIn: sumOf("cachedTokensIn"),
        reasoningTokens: sumOf("reasoningTokens"),
        tokensOut: sumOf("tokensOut"),
        byModel: models,
        perDelivery: coverage.perDelivery,
      },
      tokenCoverage: coverage.view,
      quotaShare: sampleQuota(projectId, relevantTimeEntries, deliveredIds, byId),
      contributions: contributionsIn(deliveredEntries, relevantTimeEntries),
      byCategory,
      longestOpen,
      reviewReturns: reviewReturnsIn(cards, record, inRange),
      profiles: profilesIn(record, cards, inRange, relevantTimeEntries),
      rejected: rejectedIn(cards.filter((c) => {
        const at = lastEnteredCurrentStatus.get(c.id) ?? c.createdAt;
        return c.status === "rejected" && inRange(at);
      })),
    };
  }

  // ---- organization: people and teams (officium-api.md §8.5, JAVA-57) ------------------------
}
