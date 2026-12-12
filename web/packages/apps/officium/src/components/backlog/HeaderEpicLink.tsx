"use client";

import { Link } from "@javadaba/ui/navigation";

import type { BoardCard } from "../../lib/backlog/board-copy";
import { cardEpic } from "../../lib/backlog/card-epic";
import { cardPath } from "../../lib/backlog/search-links";
import type { CardDetail } from "../../lib/backlog/types";
import { EpicLink } from "./EpicLink";

/** The card's epic above its status line: a link to the epic's own page on the page, a button that swaps the card in the dialog. */
export function HeaderEpicLink({
  projectId,
  detail,
  cards,
  surface,
  onOpenOther,
}: {
  projectId: string;
  detail: CardDetail;
  cards: BoardCard[];
  surface: "dialog" | "page";
  onOpenOther: (cardId: string) => void;
}) {
  const epic = cardEpic(detail, cards);
  if (!epic) return null;
  return (
    <EpicLink
      epic={epic}
      render={(label) =>
        epic.kind === "card" && surface === "page" ? (
          <Link href={cardPath(projectId, epic.key)} className="min-w-0 max-w-full">{label}</Link>
        ) : (
          <button type="button" onClick={() => epic.kind === "card" && onOpenOther(epic.id)} className="min-w-0 max-w-full cursor-pointer text-left">{label}</button>
        )
      }
    />
  );
}
