import { ApiError } from "../api-error";
import type { CardSpendCap, SpendCapAnswerInput, SpendCapSetting, SpendCapSettingInput } from "../spend-cap-repository";
import type { WriteResult } from "../types";
import { MemoryHoldoutChecks } from "./holdout-checks";
import { now } from "./rules";

const OFF: SpendCapSetting = { enabled: false, unit: "usd", quotaUsd: null, defaults: {}, version: 0, updatedAt: null };

/** The spend caps on the demo (card://JAVA-2157): a per-project setting and per-card overrides, off until the owner turns them on. */
export class MemorySpendCaps extends MemoryHoldoutChecks {
  private readonly spendCaps = new Map<string, SpendCapSetting>();
  private readonly cardCaps = new Map<string, number>();
  private readonly stops = new Map<string, { spent: number; cap: number; stoppedAt: string }>();

  async getSpendCaps(projectId: string): Promise<SpendCapSetting> {
    this.requireRecord(projectId);
    return { ...(this.spendCaps.get(projectId) ?? OFF) };
  }

  async setSpendCaps(projectId: string, input: SpendCapSettingInput): Promise<WriteResult<SpendCapSetting>> {
    if (this.requireRecord(projectId).project.role !== "owner") {
      throw new ApiError("forbidden", "Only the project's owner sets its spend caps", 403);
    }
    const current = this.spendCaps.get(projectId) ?? OFF;
    if (current.version !== input.expectedVersion) {
      return { error: "version_conflict", message: "The project's spend caps changed since you loaded them.", current: { ...current } };
    }
    const next: SpendCapSetting = { enabled: input.enabled, unit: input.unit, quotaUsd: input.quotaUsd ?? null,
      defaults: { ...input.defaults }, version: current.version + 1, updatedAt: now() };
    this.spendCaps.set(projectId, next);
    return { ...next };
  }

  /** Test hook: the card's run was stopped at its cap and nobody answered (the server opens this on a session report). */
  openSpendCapStop(cardKey: string, spent: number, cap: number): void {
    this.stops.set(cardKey, { spent, cap, stoppedAt: now() });
  }

  async getCardSpendCap(projectId: string, cardKey: string): Promise<CardSpendCap> {
    const setting = await this.getSpendCaps(projectId);
    const override = this.cardCaps.get(cardKey) ?? null;
    const stop = this.stops.get(cardKey) ?? null;
    const category = this.findCard(this.requireRecord(projectId), cardKey)?.category;
    const fallback = setting.enabled && category ? setting.defaults[category] ?? null : null;
    return { card: cardKey, override, inForce: override ?? fallback, unit: setting.unit, openStop: stop };
  }

  async setCardSpendCap(projectId: string, cardKey: string, amount: number): Promise<CardSpendCap> {
    if (!(amount > 0)) throw new ApiError("spend_cap_amount_invalid", "The cap must be above zero", 400);
    this.cardCaps.set(cardKey, amount);
    return this.getCardSpendCap(projectId, cardKey);
  }

  /** As the API's answers: raise stores the override above the spend, replan moves the card to Refine, reject rejects it. */
  async answerSpendCap(projectId: string, cardKey: string, input: SpendCapAnswerInput): Promise<void> {
    const stop = this.stops.get(cardKey);
    if (!stop) throw new ApiError("spend_cap_no_open_stop", "This card has no open spend-cap stop", 409);
    if (input.answer === "raise") {
      if (!(input.cap !== undefined && input.cap > stop.spent)) {
        throw new ApiError("spend_cap_raise_below_spend", "The new cap must be above the spend", 400);
      }
      this.cardCaps.set(cardKey, input.cap);
    } else {
      const card = this.findCard(this.requireRecord(projectId), cardKey);
      if (!card) throw new ApiError("card_not_found", "Card not found", 404);
      const status = input.answer === "replan" ? "refine" : "rejected";
      const rejection = input.answer === "reject" ? { reason: input.reason ?? "", note: input.note ?? "Stopped at its spend cap" } : undefined;
      const moved = await this.moveCard(projectId, card.id, { expectedVersion: card.version, status, position: 1_000_000, rejection });
      if ("error" in moved) throw new ApiError("spend_cap_move_refused", moved.message, 409);
    }
    this.stops.delete(cardKey);
  }
}
