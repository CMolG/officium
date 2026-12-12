"use client";

import { useMemo, type ReactNode } from "react";
import { FeedbackMenuScope, type MenuProviders } from "@javadaba/ui/feedback";

import type { BoardCard } from "../../lib/backlog/board-copy";
import type { LinkGroup } from "../../lib/backlog/card-link-edge";
import { CARD_LINK_MENU_KIND, cardLinkEntries } from "./card-link-menu-entries";

/**
 * The menu of a link row in a card's Links (ADR 0029): right click, the context-menu key or Shift+F10, and a long press all
 * open the same entries. It wraps only the Links section, so the comments and the editor keep their own menus.
 */
export function CardLinkMenuScope({
  allCards,
  canEdit,
  onOpenOther,
  onRemove,
  children,
}: {
  allCards: BoardCard[];
  canEdit: boolean;
  onOpenOther: (cardId: string) => void;
  onRemove: (group: LinkGroup, key: string) => void;
  children: ReactNode;
}) {
  const providers = useMemo<MenuProviders>(
    () => ({
      [CARD_LINK_MENU_KIND]: (ctx) =>
        cardLinkEntries(
          ctx.targetId ?? "",
          {
            open: (key) => {
              const card = allCards.find((c) => c.key === key);
              if (card) onOpenOther(card.id);
            },
            remove: onRemove,
          },
          canEdit,
        ),
    }),
    [allCards, canEdit, onOpenOther, onRemove],
  );
  return (
    <FeedbackMenuScope providers={providers} label="Link">
      {children}
    </FeedbackMenuScope>
  );
}
