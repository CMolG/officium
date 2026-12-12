import type { CardDetail } from "./types";

/** The groups a link row can sit in on a card: the stored kinds, with Related by split by direction. */
export type LinkGroup = "blockedBy" | "blocks" | "related" | "relatedBlockedThis" | "relatedBlockedByThis";

export interface LinkEdge {
  /** The card the edge is stored on: this one, or the other (the blocker of a "blocked by"). */
  storedOn: "this" | "other";
  type: "related" | "blocks";
  /** The card key the write names as its target. */
  target: string;
}

/** Which edge a row stands for, so removing it (and undoing that) writes the same one the link was made with. */
export function linkEdge(detail: Pick<CardDetail, "key">, group: LinkGroup, otherKey: string): LinkEdge {
  switch (group) {
    case "blockedBy":
    case "relatedBlockedThis":
      return { storedOn: "other", type: "blocks", target: detail.key };
    case "related":
      return { storedOn: "this", type: "related", target: otherKey };
    default:
      return { storedOn: "this", type: "blocks", target: otherKey };
  }
}
