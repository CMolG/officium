import type { ProductProgress } from "../metrics-types";
import { isCorrective, parseLineage } from "../quality-lineage";
import type { Card, TimeEntry } from "../types";

/** The demo's counterpart of ProductProgress. The caller has selected the cards still in Done for this period. */
export function productProgressIn(cards: Card[], timeOf: (id: string) => TimeEntry[]): ProductProgress {
  const result: ProductProgress = {
    features: 0, improvements: 0, fixes: 0, other: 0, withRegressions: 0, defects: 0,
    covered: 0, grossTokens: null, freshAndOutput: null, revenue: 0, visibility: 0, unassigned: 0,
  };
  for (const card of cards) {
    if (isCorrective(card.category) && parseLineage(card.description)) {
      result.fixes++;
      continue;
    }
    switch (card.category) {
      case "epic": continue;
      case "feature": case "userStory": result.features++; break;
      case "enhancement": result.improvements++; break;
      case "regression": case "bug": case "hotfix": result.fixes++; continue;
      default: result.other++; continue;
    }
    const revenue = card.tags.includes("goal-revenue");
    const visibility = card.tags.includes("goal-visibility");
    if (revenue) result.revenue++;
    if (visibility) result.visibility++;
    if (!revenue && !visibility) result.unassigned++;
    if (card.escapedDefects?.length) {
      result.withRegressions++;
      result.defects += card.escapedDefects.length;
    }
    const sessions = timeOf(card.id).filter((entry) => entry.tokensOut !== null);
    if (sessions.length) result.covered++;
    for (const entry of sessions) {
      const freshAndOutput = (entry.tokensIn ?? 0) + (entry.tokensOut ?? 0);
      result.freshAndOutput = (result.freshAndOutput ?? 0) + freshAndOutput;
      result.grossTokens = (result.grossTokens ?? 0) + freshAndOutput + (entry.cachedTokensIn ?? 0);
    }
  }
  return result;
}
