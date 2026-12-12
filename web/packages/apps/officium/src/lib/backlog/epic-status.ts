import type { Status } from "./types";

/**
 * An epic's status follows its children's (card://JAVA-379). The API decides it
 * (`EpicStatus.java`); this is the in-memory backend's half, and the board's reason for disabling
 * an epic's status controls. A child is open until it is closed: done, or rejected
 * (card://JAVA-1415). A rejected child never pulls its epic anywhere.
 */

/** Board order, Completed then Rejected last: the API's `Status` declaration order. */
const ORDER: readonly Status[] = ["refine", "todo", "doing", "ready", "review", "deploy", "done", "rejected"];
const rank = (status: Status) => ORDER.indexOf(status);
const closed = (status: Status) => status === "done" || status === "rejected";

/** The owner's gate (card://JAVA-2184), rejected children counting for nothing: none kept, refine;
 *  all done, done; all in deploy or done, deploy; any started and some short of deploy, doing; none
 *  started, todo. An epic has no review of its own. */
export function deriveEpicStatus(children: readonly Status[]): Status {
  const kept = children.filter((s) => s !== "rejected");
  if (kept.length === 0) return "refine";
  if (kept.every((s) => s === "done")) return "done";
  if (kept.every((s) => s === "deploy" || s === "done")) return "deploy";
  return kept.some((s) => rank(s) >= rank("doing")) ? "doing" : "todo";
}

/** The status an epic in `current` takes now, or null when it stays: a done or rejected one is
 *  left alone while none of its children is open. */
export function followEpicStatus(current: Status, children: readonly Status[]): Status | null {
  if (closed(current) && children.every(closed)) return null;
  const derived = deriveEpicStatus(children);
  return derived === current ? null : derived;
}

/** Where a person may move an epic by hand: anywhere while it has no children (JAVA-292 rules that
 *  case), to rejected once none is open, and nowhere otherwise: the checkpoints place it. */
export function epicMovableTo(childCount: number, openChildren: number, target: Status): boolean {
  return childCount === 0 || (openChildren === 0 && target === "rejected");
}

/** The API's refusal of a person's move of an epic with children, or null when it is allowed. A
 *  rejected epic is left to the rejection rules, which reopen it only in refine. */
export function epicMoveRefusal(
  current: Status,
  children: readonly Status[],
  target: Status,
): { code: "epic_children_open" | "epic_status_derived"; message: string } | null {
  if (current === "rejected") return null;
  const open = children.filter((s) => !closed(s)).length;
  if (epicMovableTo(children.length, open, target)) return null;
  if (target === "rejected") {
    return {
      code: "epic_children_open",
      message: `An epic is rejected once none of its children is open: finish or reject its ${open} open ${open === 1 ? "child" : "children"} first`,
    };
  }
  if (target === "done" && open > 0) {
    return {
      code: "epic_children_open",
      message: `An epic closes when its children do: ${open} of its ${children.length} ${children.length === 1 ? "child" : "children"} ${open === 1 ? "is" : "are"} still open`,
    };
  }
  return {
    code: "epic_status_derived",
    message:
      `An epic's status follows its checkpoints: it is ${deriveEpicStatus(children)} now, Deploy once every one is in Deploy or Done, Done once all are Done, and it has no Review of its own`,
  };
}
