import type { CardDetail } from "../card-detail-types";
import { ApiError } from "../api-error";
import { newId } from "../format";
import { MAX_HOLDOUT_CHECKS, type HoldoutCheck, type HoldoutDraft } from "../holdout-checks";
import { MemoryDocPublicLinks } from "./doc-public-links";

/** The in-memory twin of the holdout checks: a per-project switch and a per-card list, off until a person turns it on. */
export class MemoryHoldoutChecks extends MemoryDocPublicLinks {
  private readonly holdoutOn = new Set<string>();
  private readonly holdouts = new Map<string, HoldoutCheck[]>();

  async setHoldoutChecksEnabled(projectId: string, enabled: boolean): Promise<void> {
    this.requireRecord(projectId);
    if (enabled) this.holdoutOn.add(projectId);
    else this.holdoutOn.delete(projectId);
  }

  async setHoldoutChecks(projectId: string, cardId: string, checks: HoldoutDraft[]): Promise<HoldoutCheck[]> {
    if (!this.holdoutOn.has(projectId)) {
      throw new ApiError("holdout_checks_disabled", "This project has holdout checks off", 409);
    }
    if (checks.length > MAX_HOLDOUT_CHECKS || checks.some((c) => c.text.trim() === "")) {
      throw new ApiError("holdout_check_invalid", "A holdout check has text, and a card has at most 20", 400);
    }
    const stored = checks.map((c, position) => ({ id: newId("hc"), label: `H${position + 1}`, kind: c.kind, text: c.text.trim(), position }));
    this.holdouts.set(cardId, stored);
    return stored.map((c) => ({ ...c }));
  }

  override async getCard(projectId: string, keyOrId: string): Promise<CardDetail> {
    const detail = await super.getCard(projectId, keyOrId);
    if (!this.holdoutOn.has(projectId)) return detail;
    return { ...detail, holdoutChecks: (this.holdouts.get(detail.id) ?? []).map((c) => ({ ...c })) };
  }
}
