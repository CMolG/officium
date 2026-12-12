import { isVisibleDoc } from "../../docs/doc-lifecycle";
import { ApiError } from "../api-error";
import type { DocInsights, DocInsightsDay, DocInsightsRepository } from "../doc-insights-repository";
import { YOU } from "../memory-seed";
import { MemoryDocStars } from "./doc-stars";

const WINDOW_DAYS = 30;
const MIN_READERS = 3;
const DAY_MS = 86_400_000;

const dayOf = (at: number): string => new Date(at).toISOString().slice(0, 10);

/** What a spec makes the insights do: `small` pretends too few members, `uncounted` drops every open, `failing` refuses to read. */
export type DocInsightsMode = "normal" | "small" | "uncounted" | "failing";

/** Anonymous per-page daily open counts, as the API's `DocInsightsService` keeps them (JAVA-810). */
export class MemoryDocInsights extends MemoryDocStars implements DocInsightsRepository {
  private readonly counted = new Map<string, Map<string, DocInsightsDay>>();
  private readonly lastSeen = new Set<string>();
  private firstDay: string | null = null;
  private insightsMode: DocInsightsMode = "normal";

  setDocInsightsMode(mode: DocInsightsMode): void {
    this.insightsMode = mode;
  }

  async recordDocView(projectId: string, rawPath: string): Promise<void> {
    await super.recordDocView(projectId, rawPath);
    if (this.insightsMode === "uncounted") return;
    const path = this.requireDocPath(rawPath);
    const page = path === "officium" || path.startsWith("officium/") ? undefined : this.requireRecord(projectId).docs.get(path);
    if (!page) return;
    const day = dayOf(Date.now());
    const days = this.counted.get(page.id) ?? new Map<string, DocInsightsDay>();
    const entry = days.get(day) ?? { day, views: 0, readers: 0 };
    const reader = `${page.id}:${day}`;
    entry.views += 1;
    if (!this.lastSeen.has(reader)) entry.readers += 1;
    this.lastSeen.add(reader);
    days.set(day, entry);
    this.counted.set(page.id, days);
    this.firstDay ??= day;
  }

  async getDocInsights(projectId: string, rawPath: string): Promise<DocInsights> {
    if (this.insightsMode === "failing") throw new ApiError("unavailable", "Unavailable", 503);
    const record = this.requireRecord(projectId);
    const page = record.docs.get(this.requireDocPath(rawPath));
    if (!page || !isVisibleDoc(page, YOU.accountId)) throw new ApiError("doc_not_found", "No such page", 404);
    const to = dayOf(Date.now());
    const from = dayOf(Date.now() - (WINDOW_DAYS - 1) * DAY_MS);
    if (this.insightsMode === "small" || record.members.size < MIN_READERS) {
      return { available: false, reason: "small-project", from, to, countingSince: null, views: null, readers: null, days: [] };
    }
    const days: DocInsightsDay[] = [];
    for (let at = Date.parse(from); at <= Date.parse(to); at += DAY_MS) {
      days.push({ ...(this.counted.get(page.id)?.get(dayOf(at)) ?? { day: dayOf(at), views: 0, readers: 0 }) });
    }
    const sum = (key: "views" | "readers") => days.reduce((total, day) => total + day[key], 0);
    const since = this.firstDay ?? to;
    return { available: true, reason: null, from, to, countingSince: since > from ? since : null, views: sum("views"), readers: sum("readers"), days };
  }
}
