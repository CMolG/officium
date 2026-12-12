import type { CardRestrictionSet } from "../card-restriction-repository";
import { ApiPrecedence } from "./precedence";

/** `PUT /projects/{id}/cards/{key}/restriction` (card://JAVA-871). */
export class ApiCardRestriction extends ApiPrecedence {
  async setCardRestriction(projectId: string, cardKey: string, restricted: boolean): Promise<CardRestrictionSet> {
    return this.request<CardRestrictionSet>(`/projects/${projectId}/cards/${cardKey}/restriction`, {
      method: "PUT",
      body: JSON.stringify({ restricted }),
    });
  }
}