import { ApiError } from "../api-error";
import type { CardRestrictionSet } from "../card-restriction-repository";
import { MemoryRoles } from "./roles";

/** The owner's restriction switch on the demo (card://JAVA-871): only a security card has one, and the demo has no viewers to hide it from. */
export class MemoryCardRestriction extends MemoryRoles {
  async setCardRestriction(projectId: string, cardKey: string, restricted: boolean): Promise<CardRestrictionSet> {
    const record = this.requireRecord(projectId);
    if (record.project.role !== "owner") {
      throw new ApiError("forbidden", "Only the project's owner lifts or restores a card's restriction", 403);
    }
    const card = this.findCard(record, cardKey);
    if (!card || card.category !== "security") {
      throw new ApiError("not_restrictable", "Only a security card has a restriction to lift", 400);
    }
    const level = restricted ? "restricted" : "open";
    card.visibility = { level, liftedBy: null, liftedAt: restricted ? null : new Date().toISOString() };
    return { restricted, visibility: card.visibility };
  }
}