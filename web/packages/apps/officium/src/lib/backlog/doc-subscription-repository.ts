import type { DocSubscription } from "./types";

/**
 * A person's subscriptions to pages and collections (JAVA-814): the ones an edit or a comment tells them about.
 * Personal like a star: any member has them, a viewer too, and nobody reads another person's.
 */
export interface DocSubscriptionRepository {
  /** The caller's subscriptions, oldest first. One on a page the caller can no longer read is not listed. */
  listDocSubscriptions(projectId: string): Promise<DocSubscription[]>;
  /** Idempotent: subscribing again keeps the first reason. `builtin_doc_read_only`, `doc_not_found` throw. */
  subscribeDoc(projectId: string, path: string, kind?: DocSubscription["kind"]): Promise<DocSubscription>;
  /** Idempotent: leaving what the caller doesn't watch is not an error. */
  unsubscribeDoc(projectId: string, path: string, kind?: DocSubscription["kind"]): Promise<void>;
}
