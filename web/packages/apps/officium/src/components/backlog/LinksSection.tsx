"use client";

import { useState } from "react";
import { Link2, Undo2 } from "lucide-react";

import { Button, Text } from "@javadaba/ui";

import type { BoardCard } from "../../lib/backlog/board-copy";
import { cardEpic } from "../../lib/backlog/card-epic";
import { useReadOnly } from "../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../lib/backlog/repository";
import type { Card, CardDetail } from "../../lib/backlog/types";
import { AddLinkDialog } from "./AddLinkDialog";
import { CardLinkMenuScope } from "./CardLinkMenuScope";
import { LinkRow } from "./LinkRow";
import { SprintNamesProvider, useSprintNames } from "./LinkPeek";
import { LinkSection } from "./LinkSection";
import { RelatedBySection } from "./RelatedBySection";
import { useCardUnlink } from "./use-card-unlink";

export interface LinksSectionProps {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  allCards: BoardCard[];
  onOpenOther: (cardId: string) => void;
  onChanged: (next: CardDetail) => void | Promise<void>;
  reportConflict: (result: { error: "version_conflict"; message: string; current: Card }, retry: () => Promise<void>) => void;
  onError: (message: string) => void;
}

/**
 * The card's links (Off-Card, "Add a link · new"): Epic, Blocked by, Blocks, Related and Related by under one heading, and
 * the way to add one from the card. Blocks / blocked by / related stay three distinct groups over the single `blocks`
 * edge (JDB-239 directive; `related` stays separate). A viewer reads them; only an editor adds, and removes from a row's
 * menu (ADR 0029), with Undo. The epic is changed in the sidebar's Epic field, so its row only opens.
 */
export function LinksSection({ projectId, repository, detail, allCards, onOpenOther, onChanged, reportConflict, onError }: LinksSectionProps) {
  const readOnly = useReadOnly();
  const [adding, setAdding] = useState(false);
  const sprintNames = useSprintNames(projectId, repository);
  const unlink = useCardUnlink({ projectId, repository, detail, onChanged, reportConflict, onError });
  const epic = cardEpic(detail, allCards);
  const epicCard = epic?.kind === "card" ? allCards.find((c) => c.id === epic.id) : undefined;
  const empty = !epicCard && detail.blockedBy.length + detail.blocks.length + detail.related.length + detail.relatedBy.length === 0;
  if (empty && readOnly) return null;
  return (
    <CardLinkMenuScope allCards={allCards} canEdit={!readOnly} onOpenOther={onOpenOther} onRemove={(group, key) => void unlink.remove(group, key)}>
      <SprintNamesProvider value={sprintNames}>
      <section aria-label="Links" data-testid="card-links" className="flex flex-col gap-3">
        <div className="flex flex-row items-center justify-between gap-2 border-b border-[color:var(--jd-line)] pb-2">
          <h3 className="flex flex-row items-center gap-2 text-sm font-bold uppercase tracking-wide">
            <Link2 size={16} aria-hidden="true" /> Links
          </h3>
          {!readOnly && (
            <button
              type="button"
              onClick={() => setAdding(true)}
              className="flex min-h-11 cursor-pointer flex-row items-center text-xs font-semibold normal-case tracking-normal underline underline-offset-4 sm:min-h-0"
            >
              <Text>Add a link</Text>
            </button>
          )}
        </div>
        {empty && <Text className="text-sm text-[color:var(--jd-muted)]">No links yet.</Text>}
        {epicCard && (
          <section aria-label="Epic" className="flex flex-col gap-2">
            <h4 className="text-xs font-semibold uppercase tracking-wide text-[color:var(--jd-muted)]">Epic</h4>
            <LinkRow group="epic" linkKey={epicCard.key} card={epicCard} onOpen={onOpenOther} testId="card-link-epic" />
          </section>
        )}
        {detail.blockedBy.length > 0 && <LinkSection title="Blocked by" group="blockedBy" keys={detail.blockedBy} allCards={allCards} onOpenOther={onOpenOther} />}
        {detail.blocks.length > 0 && <LinkSection title="Blocks" group="blocks" keys={detail.blocks} allCards={allCards} onOpenOther={onOpenOther} />}
        {detail.related.length > 0 && <LinkSection title="Related" group="related" keys={detail.related} allCards={allCards} onOpenOther={onOpenOther} />}
        <RelatedBySection detail={detail} allCards={allCards} onOpenOther={onOpenOther} />
        {!readOnly && unlink.undoable && (
          <p role="status" data-testid="related-by-removed" className="flex flex-row items-center gap-2 text-xs">
            <Text>Link to {unlink.undoable.key} removed.</Text>
            <Button type="button" register="ui" size="sm" variant="outline" className="min-h-11 sm:min-h-0" disabled={unlink.busy} onClick={() => void unlink.undo()}>
              <Undo2 size={14} aria-hidden="true" /> <Text>Undo</Text>
            </Button>
          </p>
        )}
        {!readOnly && adding && (
          <AddLinkDialog
            projectId={projectId}
            repository={repository}
            detail={detail}
            cards={allCards}
            onClose={() => setAdding(false)}
            onChanged={onChanged}
            reportConflict={reportConflict}
          />
        )}
      </section>
      </SprintNamesProvider>
    </CardLinkMenuScope>
  );
}
