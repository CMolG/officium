"use client";

// card://JAVA-1385 [temporary]: moved from TaskModal, which React Compiler skips
"use no memo";

import { useState } from "react";

import { useReadOnly, useWritePermission } from "../../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../../lib/backlog/repository";
import type { CardDetail } from "../../../lib/backlog/types";
import { cardVisibility, hasReplyParent, type ReplyDraft, type ReplyDraftState } from "./reply-draft";
import type { OnChanged } from "./types";
import type { WritingNotesState } from "./use-writing-notes";

export interface CardCommentsInput {
  projectId: string;
  accountId?: string;
  repository: BacklogRepository;
  detail: CardDetail;
  onChanged: OnChanged;
  setError: (message: string | null) => void;
  writing: WritingNotesState;
  replyDraft?: ReplyDraftState;
  commentsPending?: boolean;
}

/** The comment composer, the reply composer and what the viewer has posted in this view. */
export function useCardComments({
  projectId, accountId, repository, detail, onChanged, setError, writing, replyDraft, commentsPending,
}: CardCommentsInput) {
  const visibility = cardVisibility(detail);
  const blocked = Boolean(commentsPending) || visibility === "redacted" || (repository.persistent && !accountId);
  const writable = !useReadOnly() && !blocked;
  const canWrite = useWritePermission(blocked);
  const [comment, setComment] = useState("");
  // A fresh composer after each comment: the editor reads its text once, on mount.
  const [composerKey, setComposerKey] = useState(0);
  const [sending, setSending] = useState(false);
  // What the viewer posted in this view shows whole (JAVA-522): they just wrote it.
  const [postedIds, setPostedIds] = useState<string[]>([]);
  const [lastPostedId, setLastPostedId] = useState<string>();
  const localDraft = useState<ReplyDraft | null>(null);
  const [draft, setDraft] = replyDraft ?? localDraft;
  const matches = draft?.projectId === projectId && draft.accountId === accountId && draft.cardId === detail.id;
  const hasParent = matches && hasReplyParent(draft, detail);
  const activeReply = writable && hasParent ? draft : null;
  if (!replyDraft && draft && (!writable || !hasParent)) setDraft(null);

  /** A top-level comment, or with `parentId` a reply to that comment (JAVA-524). */
  async function submitComment(parentId?: string) {
    const reply = parentId && activeReply?.parentId === parentId ? activeReply : null;
    const text = (parentId ? reply?.text ?? "" : comment).trim();
    if (!canWrite.current || !text || sending || reply?.submission) return;
    const submission = reply && Symbol();
    if (reply) setDraft({ ...reply, submission });
    setSending(true);
    try {
      const next = await repository.addComment(projectId, detail.id, text, parentId);
      const before = new Set(detail.comments.map((c) => c.id));
      const added = next.comments.filter((c) => !before.has(c.id));
      setPostedIds((ids) => [...ids, ...added.map((c) => c.id)]);
      setLastPostedId(added.findLast((c) => c.text === text && (c.parentId ?? undefined) === parentId)?.id);
      if (submission) {
        setDraft((current) => current?.submission === submission ? null : current);
      } else {
        setComment("");
        setComposerKey((k) => k + 1);
      }
      const changed = onChanged(next);
      void writing.noteSaved({ text });
      await changed;
    } catch (err) {
      if (submission) {
        setDraft((current) => current?.submission === submission ? { ...current, submission: null } : current);
      }
      setError(err instanceof Error ? err.message : parentId ? "Couldn't post the reply." : "Couldn't post the comment.");
    } finally {
      setSending(false);
    }
  }

  function toggleReply(commentId: string) {
    if (!canWrite.current || !detail.comments.some(({ id }) => id === commentId)) return;
    setDraft(activeReply?.parentId === commentId ? null : {
      projectId, accountId, cardId: detail.id, parentId: commentId, visibility, text: "", submission: null,
    });
  }

  function setReply(text: string) {
    if (!canWrite.current || !activeReply) return;
    setDraft((current) => current?.cardId === activeReply.cardId && current.parentId === activeReply.parentId
      ? { ...current, text } : current);
  }

  function cancelReply() {
    if (canWrite.current && activeReply) setDraft(null);
  }

  return {
    comment,
    setComment,
    composerKey,
    sending: sending || Boolean(activeReply?.submission),
    writable,
    postedIds,
    lastPostedId,
    replyingTo: activeReply?.parentId ?? null,
    cancelReply,
    reply: activeReply?.text ?? "",
    setReply,
    submitComment,
    writing,
    toggleReply,
  };
}

export type CardComments = ReturnType<typeof useCardComments>;
