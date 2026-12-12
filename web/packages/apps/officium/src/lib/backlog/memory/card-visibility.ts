import type { CardVisibility } from "../card-restriction-repository";
import type { Card } from "../types";

const PLACEHOLDER_TITLE = "Restricted security card";

/** The demo's twin of the server's `CardVisibility` (card://JAVA-871): a security card is restricted until it is done or its owner lifts it. */
function visibilityOf(card: Card): CardVisibility {
  if (card.visibility) return card.visibility;
  return { level: card.status === "done" ? "open" : "restricted", liftedBy: null, liftedAt: null };
}

/** A card as `role` sees it: an editor or an owner keeps the text and gets the marker; a viewer gets the placeholder. */
export function seenBy<T extends Card>(role: string, card: T): T {
  if (card.category !== "security") return card;
  const visibility = visibilityOf(card);
  if (visibility.level === "open" || role === "owner" || role === "editor") return { ...card, visibility };
  return { ...card, title: PLACEHOLDER_TITLE, excerpt: "", tags: [], visibility: { ...visibility, level: "redacted" } };
}
