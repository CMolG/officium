import type { BoardCard } from "./board-copy";
import type { CardDetail } from "./types";

/** The epic a card names: a card of the project, or free text an agent wrote that names no epic card. */
export type CardEpic = { kind: "card"; key: string; id: string; title: string } | { kind: "text"; text: string };

/**
 * Resolves a card's `epic` field (a key or a title, any case) against the project's epic cards. An epic is not in an epic,
 * and a blank field has none.
 */
export function cardEpic(
  detail: Pick<CardDetail, "id" | "category" | "epic">,
  cards: Pick<BoardCard, "id" | "key" | "title" | "category">[],
): CardEpic | null {
  const current = detail.epic?.trim();
  if (detail.category === "epic" || !current) return null;
  const needle = current.toLowerCase();
  const named = cards.find(
    (card) => card.category === "epic" && card.id !== detail.id && (card.key.toLowerCase() === needle || card.title.toLowerCase() === needle),
  );
  return named ? { kind: "card", key: named.key, id: named.id, title: named.title } : { kind: "text", text: current };
}
