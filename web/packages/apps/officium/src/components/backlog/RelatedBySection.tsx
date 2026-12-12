"use client";

import type { BoardCard } from "../../lib/backlog/board-copy";
import type { LinkGroup } from "../../lib/backlog/card-link-edge";
import type { Card, CardDetail } from "../../lib/backlog/types";
import { LinkRow } from "./LinkRow";

type RelatedBy = Card["relatedBy"][number];

const DIRECTION_TEXT: Record<RelatedBy["direction"], string> = {
  blockedThis: "blocked this card",
  blockedByThis: "this card blocked it",
};

const GROUP: Record<RelatedBy["direction"], LinkGroup> = {
  blockedThis: "relatedBlockedThis",
  blockedByThis: "relatedBlockedByThis",
};

/**
 * "Related by" (JAVA-1114): the cards joined to this one by a `blocks` link whose blocker finished. Removing one is in the
 * row's menu, like every link, and removes that same `blocks` edge from either end.
 */
export function RelatedBySection({
  detail,
  allCards,
  onOpenOther,
}: {
  detail: CardDetail;
  allCards: BoardCard[];
  onOpenOther: (cardId: string) => void;
}) {
  if (detail.relatedBy.length === 0) return null;
  return (
    <section aria-label="Related by" data-testid="related-by" className="flex flex-col gap-2">
      <h4 className="text-xs font-semibold uppercase tracking-wide text-[color:var(--jd-muted)]">Related by</h4>
      <div className="flex flex-col gap-2">
        {detail.relatedBy.map((entry) => (
          <LinkRow
            key={entry.key}
            group={GROUP[entry.direction]}
            linkKey={entry.key}
            // A finished card is fetched after the board (use-linkable-cards): until then the key chip names it, once.
            card={allCards.find((c) => c.key === entry.key)}
            onOpen={onOpenOther}
            detail={<span className="text-xs text-[color:var(--jd-muted)]">{DIRECTION_TEXT[entry.direction]}</span>}
          />
        ))}
      </div>
    </section>
  );
}
