import type { Dispatch, SetStateAction } from "react";

import type { CardDetail } from "../../../lib/backlog/types";

export interface ReplyDraft {
  projectId: string;
  accountId: string | undefined;
  cardId: string;
  parentId: string;
  visibility: ReturnType<typeof cardVisibility>;
  text: string;
  submission: symbol | null;
}

export type ReplyDraftState = [ReplyDraft | null, Dispatch<SetStateAction<ReplyDraft | null>>];

export function cardVisibility(card: Pick<CardDetail, "visibility">) {
  return card.visibility?.level ?? "open";
}

export function hasReplyParent(draft: ReplyDraft, detail: CardDetail) {
  return draft.visibility === cardVisibility(detail) && detail.comments.some(({ id }) => id === draft.parentId);
}
