import type { DocSubscriptionRepository } from "../doc-subscription-repository";
import type { DocSubscription } from "../types";
import { isVisibleDoc } from "../../docs/doc-lifecycle";
import { depthOf } from "../../docs/doc-tree";
import { ApiError } from "../api-error";
import { YOU } from "../memory-seed";
import { now } from "./rules";
import { MemoryDocInsights } from "./doc-insights";

/** A person's subscriptions, as the API's `DocSubscriptionService` has them, held by path for the tab's life. */
export class MemoryDocSubscriptions extends MemoryDocInsights implements DocSubscriptionRepository {
  private readonly subscriptions = new Map<string, DocSubscription[]>();

  async listDocSubscriptions(projectId: string): Promise<DocSubscription[]> {
    this.requireRecord(projectId);
    return [...(this.subscriptions.get(projectId) ?? [])];
  }

  async subscribeDoc(projectId: string, rawPath: string, kind: DocSubscription["kind"] = "page"): Promise<DocSubscription> {
    const path = this.requireWritableDocPath(projectId, rawPath);
    if (kind !== "page" && kind !== "collection") throw new ApiError("invalid_subscription_kind", "`kind` is page or collection", 400);
    const held = this.subscriptions.get(projectId) ?? [];
    const existing = held.find((entry) => entry.kind === kind && entry.path === path);
    if (existing) return existing;
    const record = this.requireRecord(projectId);
    const page = [...record.docs.values()].find((candidate) => candidate.path === path && !candidate.template && isVisibleDoc(candidate, YOU.accountId));
    if (kind === "page" && !page) throw new ApiError("doc_not_found", "No such page", 404);
    if (kind === "collection") {
      if (depthOf(path) !== 1) throw new ApiError("not_a_collection", "Only a collection (a first path segment) can be subscribed to as one", 400);
      const { collections } = await this.getDocTree(projectId);
      if (!collections.some((node) => node.path === path)) throw new ApiError("doc_node_not_found", "No such collection", 404);
    }
    const created: DocSubscription = { kind, path, name: page?.title ?? path, reason: "manual", createdAt: now() };
    this.subscriptions.set(projectId, [...held, created]);
    return created;
  }

  async unsubscribeDoc(projectId: string, rawPath: string, kind: DocSubscription["kind"] = "page"): Promise<void> {
    const path = this.requireWritableDocPath(projectId, rawPath);
    this.subscriptions.set(projectId, (this.subscriptions.get(projectId) ?? []).filter((entry) => !(entry.kind === kind && entry.path === path)));
  }
}
