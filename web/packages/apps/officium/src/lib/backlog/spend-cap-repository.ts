import type { WriteResult } from "./types";

// Spend caps (card://JAVA-2157): the project's setting, a card's cap and the three answers to a stopped card.

export type SpendCapUnit = "usd" | "quota-share";
export type SpendCapAnswer = "raise" | "replan" | "reject";

/** A project's caps. `version` 0 is a project that never set them (off). Defaults are per category. */
export interface SpendCapSetting {
  enabled: boolean;
  unit: SpendCapUnit;
  quotaUsd: number | null;
  defaults: Record<string, number>;
  version: number;
  updatedAt: string | null;
}

export interface SpendCapSettingInput {
  expectedVersion: number;
  enabled: boolean;
  unit: SpendCapUnit;
  quotaUsd?: number | null;
  defaults: Record<string, number>;
}

/** The card's own cap, the one in force and, while its run is stopped and nobody answered, the stop. */
export interface CardSpendCap {
  card: string;
  override: number | null;
  inForce: number | null;
  unit: SpendCapUnit;
  openStop: { spent: number; cap: number; stoppedAt: string } | null;
}

export interface SpendCapAnswerInput {
  answer: SpendCapAnswer;
  cap?: number;
  reason?: string;
  note?: string;
}

export interface SpendCapRepository {
  getSpendCaps(projectId: string): Promise<SpendCapSetting>;
  /** Owner only (`403`, thrown). A stale version answers the conflict shape with the current setting. */
  setSpendCaps(projectId: string, input: SpendCapSettingInput): Promise<WriteResult<SpendCapSetting>>;
  getCardSpendCap(projectId: string, cardKey: string): Promise<CardSpendCap>;
  setCardSpendCap(projectId: string, cardKey: string, amount: number): Promise<CardSpendCap>;
  /** A person's answer to a stopped card; `spend_cap_*` errors throw. */
  answerSpendCap(projectId: string, cardKey: string, input: SpendCapAnswerInput): Promise<void>;
}
