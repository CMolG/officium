import { useState } from "react";

import type { BoardCard } from "../../../lib/backlog/board-copy";
import type { CardDetail } from "../../../lib/backlog/types";
import { cardVisibility, hasReplyParent, type ReplyDraft } from "../task-modal/reply-draft";

/** card://JAVA-3055: linked-card loading unmounts the modal while the board's selection lives on. */
export function useBoardReplyDraft(cards: BoardCard[] | null, resolvedDetail: CardDetail | undefined, canKeepDraft: boolean) {
  const state = useState<ReplyDraft | null>(null);
  const [draft, setDraft] = state;
  if (draft) {
    const face = cards?.find(({ id }) => id === draft.cardId);
    if (!canKeepDraft || (face && cardVisibility(face) !== draft.visibility) ||
      (resolvedDetail?.id === draft.cardId && !hasReplyParent(draft, resolvedDetail))) {
      setDraft(null);
    }
  }
  return state;
}
