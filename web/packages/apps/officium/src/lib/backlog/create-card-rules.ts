import type { Executor } from "./types";

/** The server reads a human card's reason from this line of its description (WakeReasons.LINE_LABEL). */
const WAKE_LINE = /^Wakes a person:.*\n?/im;

/** The description with its `Wakes a person: <reason>` line written, replacing one that was already there. */
export function withWakeLine(description: string, reason: string): string {
  const rest = description.replace(WAKE_LINE, "").trimEnd();
  return `${rest}${rest ? "\n\n" : ""}Wakes a person: ${reason}\n`;
}

/** What still blocks "Create card", in the order the form asks; null when nothing does. An empty reason list means the check is off. */
export function missingForCreate(form: { title: string; executor: Executor; hasAssignee: boolean; reasons: number; wakeReason: string | null }): string | null {
  if (!form.title.trim()) return "Add a title to create the card.";
  if (form.executor !== "human") return null;
  if (!form.hasAssignee) return "Pick who does it.";
  return form.reasons > 0 && !form.wakeReason ? "Pick why it wakes a person." : null;
}
