import type { AgentWindow } from "./agent-window-types";

/** A window as people know it: the folder it runs in, then the computer (JAVA-2082). */
const plainName = (w: AgentWindow) => w.label ?? w.machine ?? `Window ${w.sessionId.slice(0, 8)}`;

const lastSegment = (path: string | null | undefined) => path?.split(/[\\/]/).filter(Boolean).pop() ?? null;

const openedAt = (iso: string | null) =>
  iso ? `opened ${new Date(iso).toLocaleTimeString("en-US", { hour: "2-digit", minute: "2-digit" })}` : null;

/** What tells a window from its namesakes, from the most to the least meaningful. The last always exists. */
const TELLERS: ((w: AgentWindow) => string | null)[] = [
  (w) => w.telemetry?.sessionName ?? null,
  (w) => lastSegment(w.telemetry?.gitWorktree),
  (w) => openedAt(w.registeredAt),
  (w) => `session ${w.sessionId.slice(0, 8)}`,
];

/**
 * Each window's name by session id. A name nobody else has stays plain; windows sharing one get a suffix
 * from the first source that tells them apart (its session name, its worktree, the time it opened, and
 * last its session id), so two names in one list are never equal.
 */
export function windowNames(windows: AgentWindow[]): Map<string, string> {
  const byPlain = new Map<string, AgentWindow[]>();
  for (const w of windows) byPlain.set(plainName(w), [...(byPlain.get(plainName(w)) ?? []), w]);

  const names = new Map<string, string>();
  for (const [plain, group] of byPlain) {
    if (group.length === 1) {
      names.set(group[0].sessionId, plain);
      continue;
    }
    for (const w of group) {
      const tell = TELLERS.map((teller) => {
        const mine = teller(w);
        return mine !== null && group.every((o) => o === w || teller(o) !== mine) ? mine : null;
      }).find((found) => found !== null);
      names.set(w.sessionId, `${plain} (${tell ?? TELLERS[3](w)})`);
    }
  }
  return names;
}

/** One window's name among the others the person has open. */
export const windowNameIn = (window: AgentWindow, windows: AgentWindow[]): string =>
  windowNames(windows).get(window.sessionId) ?? plainName(window);
