/** What a sprint's forecast reads from the project's own history (card://JAVA-2399). A forecast is shown, never imposed. */

export interface FinishedWork {
  /** Hours the card was estimated at; 0 when nobody estimated it. */
  estimate: number;
  /** When it reached Done. */
  doneAt: string;
}

/** The history window and the least it takes to say anything: below it the forecast is absent, not a guess. */
export const WINDOW_DAYS = 28;
export const MIN_CARDS = 5;
export const MIN_DAYS = 3;
const DAY = 86_400_000;

export interface Throughput {
  hoursPerDay: number;
  cards: number;
  days: number;
  /** "Why?": the inputs, in the words the line prints. */
  why: string;
}

/** Estimated hours finished per day over the last 28 days, or null with too little history (fewer than 5 estimated cards, or a span under 3 days). */
export function throughput(finished: readonly FinishedWork[], now: Date): Throughput | null {
  const since = now.getTime() - WINDOW_DAYS * DAY;
  const counted = finished.filter((f) => f.estimate > 0 && Date.parse(f.doneAt) >= since);
  if (counted.length < MIN_CARDS) return null;
  const first = Math.min(...counted.map((f) => Date.parse(f.doneAt)));
  const days = Math.max(1, Math.ceil((now.getTime() - first) / DAY));
  if (days < MIN_DAYS) return null;
  const hours = counted.reduce((sum, f) => sum + f.estimate, 0);
  const hoursPerDay = hours / days;
  const why = `${counted.length} estimated cards finished in the last ${days} days, ${hours} h in all, so ${hoursPerDay.toFixed(1)} h a day. A forecast from that pace, not a deadline.`;
  return { hoursPerDay, cards: counted.length, days, why };
}

/** The day the sprint's remaining estimated hours would be finished at that pace; a forecast, labeled so wherever it shows. */
export function forecastDate(remainingHours: number, rate: Throughput, now: Date): Date {
  return new Date(now.getTime() + Math.ceil(remainingHours / rate.hoursPerDay) * DAY);
}

/** What a sprint holds: its planned days times the pace; null without both. */
export function capacityHours(sprint: { startDate: string | null; endDate: string | null }, rate: Throughput | null): number | null {
  if (!rate || !sprint.startDate || !sprint.endDate) return null;
  const days = Math.round((Date.parse(sprint.endDate) - Date.parse(sprint.startDate)) / DAY) + 1;
  return days > 0 ? Math.round(days * rate.hoursPerDay) : null;
}

export interface Fit {
  capacity: number;
  /** Estimated hours that fit, in rank order. */
  used: number;
  /** Keys that do not fit: they stay out. */
  stayOut: string[];
  /** Keys with no estimate: listed, never counted as zero. */
  notEstimated: string[];
}

/** Fits cards in the order given: the first that would pass the capacity and every one after it stay out. */
export function fit(cards: readonly { key: string; estimate: number }[], capacity: number): Fit {
  const result: Fit = { capacity, used: 0, stayOut: [], notEstimated: [] };
  for (const c of cards) {
    if (c.estimate <= 0) result.notEstimated.push(c.key);
    else if (result.stayOut.length === 0 && result.used + c.estimate <= capacity) result.used += c.estimate;
    else result.stayOut.push(c.key);
  }
  return result;
}

/** "Fits: 4 of 6 h, WEB-35 stays out": the sentence the sprint and a drop into it print. */
export function fitSentence(f: Fit): string {
  const base = `Fits: ${f.used} of ${f.capacity} h`;
  const out = f.stayOut.length ? `, ${f.stayOut.join(", ")} ${f.stayOut.length === 1 ? "stays" : "stay"} out` : "";
  const none = f.notEstimated.length ? `. Not estimated: ${f.notEstimated.join(", ")}` : "";
  return base + out + none;
}

/** What a drop into a sprint says when it overflows: the card lands last, so it is the one that stays out. Null when all fits, the target is the Backlog, or no capacity is known. */
export function fitNotice(
  sprints: readonly { id: string; startDate: string | null; endDate: string | null }[] | null,
  targetId: string | null,
  cards: readonly { key: string; estimate: number }[],
  rate: Throughput | null,
): string | null {
  const sprint = sprints?.find((s) => s.id === targetId);
  const capacity = sprint ? capacityHours(sprint, rate) : null;
  const result = capacity === null ? null : fit(cards, capacity);
  return result && result.stayOut.length > 0 ? fitSentence(result) : null;
}
