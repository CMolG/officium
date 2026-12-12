/** One counted UTC day of a page: opens by the app and the people who opened it (anonymous, JAVA-810). */
export interface DocInsightsDay {
  day: string;
  views: number;
  readers: number;
}

/**
 * A page's last 30 days (officium-api §8.21). `available` false: fewer than three people can read the docs, so the
 * API answers no figure at all (`views`, `readers` null, `days` empty). `countingSince` is set while the window
 * reaches back before the first count.
 */
export interface DocInsights {
  available: boolean;
  reason: "small-project" | null;
  from: string;
  to: string;
  countingSince: string | null;
  views: number | null;
  readers: number | null;
  days: DocInsightsDay[];
}

export interface DocInsightsRepository {
  getDocInsights(projectId: string, path: string): Promise<DocInsights>;
}
