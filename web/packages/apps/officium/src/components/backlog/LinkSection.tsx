"use client";

import type { BoardCard } from "../../lib/backlog/board-copy";
import type { LinkGroup } from "../../lib/backlog/card-link-edge";
import { LinkRow } from "./LinkRow";

export function LinkSection({
  title,
  group,
  keys,
  allCards,
  onOpenOther,
}: {
  title: string;
  group: LinkGroup;
  keys: string[];
  allCards: BoardCard[];
  onOpenOther: (cardId: string) => void;
}) {
  return (
    <section aria-label={title} className="flex flex-col gap-2">
      <h4 className="text-xs font-semibold uppercase tracking-wide text-[color:var(--jd-muted)]">{title}</h4>
      <div className="flex flex-col gap-2">
        {keys.map((key) => {
          const card = allCards.find((c) => c.key === key);
          return card ? <LinkRow key={key} group={group} linkKey={key} card={card} onOpen={onOpenOther} /> : null;
        })}
      </div>
    </section>
  );
}
