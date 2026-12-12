/* UndoNotice: the labels both halves read (JAVA-1900). No React, no DOM. */

export interface UndoNoticeLabels {
  undo: string;
  undoing: string;
  retry: string;
  dismiss: string;
}

export const DEFAULT_UNDO_LABELS: UndoNoticeLabels = { undo: "Undo", undoing: "Undoing…", retry: "Try again", dismiss: "Dismiss" };

export function undoSentence(state: { phase: string; offer: { message: string; undone: string; undoing?: string }; error?: string } | null): string {
  if (!state) return "";
  if (state.phase === "undone") return state.offer.undone;
  if (state.phase === "undoing") return state.offer.undoing ?? state.offer.message;
  if (state.phase === "failed") return state.error ?? "";
  return state.offer.message;
}
