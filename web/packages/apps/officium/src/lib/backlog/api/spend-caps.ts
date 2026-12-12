import type { CardSpendCap, SpendCapAnswerInput, SpendCapSetting, SpendCapSettingInput } from "../spend-cap-repository";
import type { WriteResult } from "../types";
import { ApiHoldoutChecks } from "./holdout-checks";

/** `GET`/`PUT /projects/{id}/spend-caps`, a card's `spend-cap` and its `spend-cap/answer` (card://JAVA-2157). */
export class ApiSpendCaps extends ApiHoldoutChecks {
  async getSpendCaps(projectId: string): Promise<SpendCapSetting> {
    return this.request<SpendCapSetting>(`/projects/${projectId}/spend-caps`);
  }

  async setSpendCaps(projectId: string, input: SpendCapSettingInput): Promise<WriteResult<SpendCapSetting>> {
    return this.requestVersioned<SpendCapSetting>(`/projects/${projectId}/spend-caps`, { method: "PUT", body: JSON.stringify(input) });
  }

  async getCardSpendCap(projectId: string, cardKey: string): Promise<CardSpendCap> {
    return this.request<CardSpendCap>(`/projects/${projectId}/cards/${cardKey}/spend-cap`);
  }

  async setCardSpendCap(projectId: string, cardKey: string, amount: number): Promise<CardSpendCap> {
    return this.request<CardSpendCap>(`/projects/${projectId}/cards/${cardKey}/spend-cap`, { method: "PUT", body: JSON.stringify({ amount }) });
  }

  async answerSpendCap(projectId: string, cardKey: string, input: SpendCapAnswerInput): Promise<void> {
    await this.request<unknown>(`/projects/${projectId}/cards/${cardKey}/spend-cap/answer`, { method: "POST", body: JSON.stringify(input) });
  }
}
