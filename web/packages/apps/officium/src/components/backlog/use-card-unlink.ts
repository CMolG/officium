"use client";

import { useCallback, useState } from "react";

import { linkEdge, type LinkGroup } from "../../lib/backlog/card-link-edge";
import { useWritePermission } from "../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../lib/backlog/repository";
import { isConflict, type Card, type CardDetail } from "../../lib/backlog/types";

export interface CardUnlinkDeps {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  onChanged: (next: CardDetail) => void | Promise<void>;
  reportConflict: (result: { error: "version_conflict"; message: string; current: Card }, retry: () => Promise<void>) => void;
  onError: (message: string) => void;
}

export interface RemovedLink {
  cardId: string;
  group: LinkGroup;
  key: string;
}

/**
 * Removes a link from a card, whichever group it sits in, and undoes it. The edge is written through the card it is stored
 * on (a blocker's `blocks` edge lives on the blocker), at the version that card has now.
 */
export function useCardUnlink({ projectId, repository, detail, onChanged, reportConflict, onError }: CardUnlinkDeps) {
  const canWrite = useWritePermission();
  const [busy, setBusy] = useState(false);
  const [removed, setRemoved] = useState<RemovedLink | null>(null);

  const change = useCallback(
    async (group: LinkGroup, key: string, action: "link" | "unlink"): Promise<boolean> => {
      if (!canWrite.current) return false;
      const edge = linkEdge(detail, group, key);
      setBusy(true);
      try {
        const source = edge.storedOn === "this" ? detail : await repository.getCard(projectId, key);
        if (!canWrite.current) return false;
        const input = { expectedVersion: source.version, type: edge.type, target: edge.target };
        const result =
          action === "link" ? await repository.linkCard(projectId, source.id, input) : await repository.unlinkCard(projectId, source.id, input);
        if (isConflict(result)) {
          reportConflict(result, async () => {
            await change(group, key, action);
          });
          return false;
        }
        await onChanged(await repository.getCard(projectId, detail.id));
        return true;
      } catch (err) {
        onError(err instanceof Error ? err.message : "Couldn't change the link.");
        return false;
      } finally {
        setBusy(false);
      }
    },
    [canWrite, detail, onChanged, onError, projectId, repository, reportConflict],
  );

  const remove = useCallback(
    async (group: LinkGroup, key: string) => {
      if (await change(group, key, "unlink")) setRemoved({ cardId: detail.id, group, key });
    },
    [change, detail.id],
  );

  const undo = useCallback(async () => {
    if (!removed) return;
    const entry = removed;
    setRemoved(null);
    await change(entry.group, entry.key, "link");
  }, [change, removed]);

  return { busy, remove, undo, undoable: removed && removed.cardId === detail.id ? removed : null };
}
