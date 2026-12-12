import type { Metrics } from "../../lib/backlog/types";

const emptyCounts = { tokensIn: 0, cachedTokensIn: 0, tokensOut: 0, reasoningTokens: 0 };

export const emptyMetrics: Metrics = {
  period: { from: "2026-07-08", to: "2026-07-08", sprintId: null },
  delivered: 0,
  hours: { total: 0, manual: 0, imputed: 0, refine: 0, test: 0, work: 0 },
  tokens: { ...emptyCounts, byModel: [] },
  contributions: [],
  byCategory: [],
  longestOpen: [],
  rejected: { total: 0, byReason: [], byCategory: [] },
  reviewReturns: { total: 0, byReason: [], byCategory: [], firstTimePass: { passed: 0, firstTime: 0, share: null } },
};

export const progress = {
  features: 2, improvements: 1, fixes: 3, other: 1,
  withRegressions: 1, defects: 2, covered: 2, grossTokens: 14000, freshAndOutput: 3200,
  revenue: 1, visibility: 1, unassigned: 1,
};
