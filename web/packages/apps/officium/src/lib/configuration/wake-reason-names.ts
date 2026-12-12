// The memory build's wake-reason store and the line rule (JAVA-1831), apart from the repository so the card reads can
// import it without a cycle. The server's rule: the card's `Wakes a person:` line names a reason by id or by name.
import type { WakeReasonSettings } from "./wake-reasons";

export const OFF_WAKE_REASONS: WakeReasonSettings = { reasons: [], unnamed: [], version: 0, updatedAt: null };
export const wakeReasonLists = new Map<string, WakeReasonSettings>();

export const memoryWakeReasons = (projectId: string): WakeReasonSettings => wakeReasonLists.get(projectId) ?? OFF_WAKE_REASONS;

/** The name of the listed reason a description's `Wakes a person:` line names, or null. A leading `1.` and a trailing period are dropped. */
export function wakeReasonNamed(projectId: string, description: string | undefined): string | null {
  const line = /^Wakes a person:[ \t]*(.+)$/im.exec(description ?? "");
  if (!line) return null;
  const value = line[1].trim().replace(/^\d+\.\s*/, "").replace(/\.$/, "").trim().toLowerCase();
  const found = memoryWakeReasons(projectId).reasons.find((r) => r.id.toLowerCase() === value || r.name.trim().toLowerCase() === value);
  return found ? found.name.trim() : null;
}

/** A card with its `wakeReason` filled, the way the API's card views carry it. Only human cards can name one. */
export function withWakeReason<C extends { executor: string; description?: string }>(projectId: string, card: C): C & { wakeReason: string | null } {
  return { ...card, wakeReason: card.executor === "human" ? wakeReasonNamed(projectId, card.description) : null };
}
