import type { HoldoutCheck, HoldoutDraft } from "../holdout-checks";
import { ApiDocPublicLinks } from "./doc-public-links";

/** `PUT /projects/{id}/quality-settings` and `PUT .../cards/{cardId}/holdout-checks` (card://JAVA-2156). */
export class ApiHoldoutChecks extends ApiDocPublicLinks {
  async setHoldoutChecksEnabled(projectId: string, enabled: boolean): Promise<void> {
    await this.request<unknown>(`/projects/${projectId}/quality-settings`, {
      method: "PUT",
      body: JSON.stringify({ holdoutChecks: { enabled } }),
    });
  }

  async setHoldoutChecks(projectId: string, cardId: string, checks: HoldoutDraft[]): Promise<HoldoutCheck[]> {
    return this.request<HoldoutCheck[]>(`/projects/${projectId}/cards/${cardId}/holdout-checks`, {
      method: "PUT",
      body: JSON.stringify({ checks }),
    });
  }
}
