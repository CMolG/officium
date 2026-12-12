import type { Card } from "../../lib/backlog/types";

interface Listed {
  card: Card;
}

/**
 * JAVA-1133: how the Needs you lane sorts what it was handed. An AI card listed with its open request is a
 * "Waiting for you" chip (`carried`); when the board's live request context already shows that request, the item is
 * dropped so one request is never two chips. Everything else is a plain card chip.
 */
export function splitNeedsYou<T extends Listed>(listed: readonly T[], liveCardIds: ReadonlySet<string>) {
  const carries = (item: T) => Boolean(item.card.request) && item.card.executor !== "human";
  const all = listed.filter((item) => !(carries(item) && liveCardIds.has(item.card.id)));
  return { all, carried: all.filter(carries), plain: all.filter((item) => !carries(item)) };
}
