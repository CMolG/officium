/**
 * The summons (JAVA-1145, officium-api.md §4.6): the forms and requests the person's agents wait on, shown
 * as non-blocking toasts (JAVA-1624). These are the shapes the server answers with.
 */
export interface SummonsItem {
  /** `request:<id>` or `form:<card id>`: stable while the item is pending. */
  id: string;
  kind: "form" | "request";
  cardId: string;
  cardKey: string;
  cardTitle: string;
  /** The AI card(s) that wait on it. */
  unblocks: string | null;
  requestId: string | null;
  action: string | null;
  detail: string | null;
}

export interface Summons {
  id: string;
  projectId: string;
  round: number;
  /** What is still pending: an answered item has left. */
  items: SummonsItem[];
  summonedAt: string;
  delivered: boolean;
  shownAt: string | null;
  seenAt: string | null;
  snoozedUntil: string | null;
  /** False for a viewer of the project: the toast says so instead of offering Answer. */
  canAnswer: boolean;
}

/** What the host needs of the server, so the memory build can stand in for it. */
export interface SummonsClient {
  list(): Promise<Summons[]>;
  /** The summons showed as toasts; `seen` when its tab is visible and focused. */
  shown(summonsId: string, seen: boolean): Promise<void>;
  /** Later: the server asks again in 15 minutes. */
  snooze(summonsId: string): Promise<void>;
  /** Called when the server says the summons changed; returns the unsubscribe. */
  subscribe(onChange: () => void): () => void;
}

/** The project an `/app/p/<projectId>/...` address is in, or null outside any project. */
export function projectIdOf(pathname: string): string | null {
  return /^\/app\/p\/([^/]+)/.exec(pathname)?.[1] ?? null;
}

export interface SummonsPick {
  /** The round whose items show as toasts: the one a link named, else the open project's. */
  here: Summons | null;
  /** Every other pending round: signalled once each, without its items (JAVA-1533). */
  elsewhere: Summons[];
}

/**
 * What to show now (JAVA-1533): items only for the project the person is in, or for the round a link
 * named wherever it lands; every other pending round is a one-line cue. Snoozed rounds stay quiet.
 */
export function pickSummons(all: Summons[], now: number, named: string | null, projectId: string | null): SummonsPick {
  const pending = all.filter(
    (s) => s.items.length > 0 && (s.id === named || s.snoozedUntil === null || Date.parse(s.snoozedUntil) <= now),
  );
  const here = pending.find((s) => s.id === named) ?? pending.find((s) => s.projectId === projectId) ?? null;
  return { here, elsewhere: pending.filter((s) => s !== here) };
}

export const SUMMONS_PARAMS = ["view", "projectId", "summons"] as const;
