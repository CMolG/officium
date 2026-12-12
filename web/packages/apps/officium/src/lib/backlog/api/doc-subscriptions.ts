import type { DocSubscriptionRepository } from "../doc-subscription-repository";
import type { DocSubscription } from "../types";
import { ApiDocInsights } from "./doc-insights";

/** A person's subscriptions (JAVA-814): `…/docs:subscriptions`, and `…/docs/<path>:subscribe` to watch or leave. */
export class ApiDocSubscriptions extends ApiDocInsights implements DocSubscriptionRepository {
  private subscribeUrl(projectId: string, path: string): string {
    return `/projects/${projectId}/docs/${path.split("/").map(encodeURIComponent).join("/")}:subscribe`;
  }

  async listDocSubscriptions(projectId: string): Promise<DocSubscription[]> {
    return this.request<DocSubscription[]>(`/projects/${projectId}/docs:subscriptions`);
  }

  async subscribeDoc(projectId: string, path: string, kind: DocSubscription["kind"] = "page"): Promise<DocSubscription> {
    return this.request<DocSubscription>(this.subscribeUrl(projectId, path), { method: "POST", body: JSON.stringify({ kind }) });
  }

  async unsubscribeDoc(projectId: string, path: string, kind: DocSubscription["kind"] = "page"): Promise<void> {
    await this.request<void>(`${this.subscribeUrl(projectId, path)}?kind=${kind}`, { method: "DELETE" });
  }
}
