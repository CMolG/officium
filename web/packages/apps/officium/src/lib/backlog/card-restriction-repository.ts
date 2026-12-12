import type { PrecedenceRepository } from "./precedence-repository";

/**
 * Who can read a card's text (card://JAVA-871): `open` for everyone with access, `restricted` for a reader the
 * restriction still holds back from nobody (an owner or editor), `redacted` for a viewer, who gets a placeholder.
 */
export interface CardVisibility {
  level: "open" | "restricted" | "redacted";
  liftedBy: string | null;
  liftedAt: string | null;
}

/** What `PUT /projects/{id}/cards/{key}/restriction` answers: whether the card is restricted now. */
export interface CardRestrictionSet {
  restricted: boolean;
  visibility: CardVisibility;
}

/** The owner's per-card switch (it extends the precedence repository only to keep `BacklogRepository`'s extends line, a file over the size bar, from growing) on a security card (card://JAVA-871): it is restricted until done unless lifted. */
export interface CardRestrictionRepository extends PrecedenceRepository {
  setCardRestriction(projectId: string, cardKey: string, restricted: boolean): Promise<CardRestrictionSet>;
}