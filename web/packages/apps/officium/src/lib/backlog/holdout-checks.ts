// Holdout checks (card://JAVA-2156): the wire shape and the port. A project that has them off sends none.
import type { CardDetail } from "./card-detail-types";

export type HoldoutKind = "scenario" | "command";

export interface HoldoutCheck {
  id: string;
  /** H1..Hn by position; the reviewer answers each label. */
  label: string;
  kind: HoldoutKind;
  text: string;
  position: number;
}

export interface HoldoutDraft {
  kind: HoldoutKind;
  text: string;
}

export const MAX_HOLDOUT_CHECKS = 20;
export const MAX_HOLDOUT_TEXT = 2000;

export interface HoldoutChecksRepository {
  /** Turns the project's holdout checks on or off (owner only; `403`, thrown). */
  setHoldoutChecksEnabled(projectId: string, enabled: boolean): Promise<void>;
  /** Replaces the card's checks (`[]` removes them); `holdout_checks_disabled` (409) throws when the project has them off. */
  setHoldoutChecks(projectId: string, cardId: string, checks: HoldoutDraft[]): Promise<HoldoutCheck[]>;
}

/** Whether the card's project has holdout checks on: only then does the detail carry the list (possibly empty). */
export const holdoutChecksOn = (detail: CardDetail): boolean => Array.isArray(detail.holdoutChecks);
