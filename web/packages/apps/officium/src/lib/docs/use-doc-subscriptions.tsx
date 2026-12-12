"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";

import type { BacklogRepository } from "../backlog/repository";
import type { DocSubscription } from "../backlog/types";

const messageOf = (err: unknown) => (err instanceof Error ? err.message : "Couldn't reach the Officium API.");

export interface DocSubscriptionsValue {
  /** The caller's subscriptions; null until the first read. */
  subscriptions: DocSubscription[] | null;
  /** Why the last change failed, for the control that asked for it; null after the next success. */
  failure: string | null;
  isSubscribed: (path: string, kind: DocSubscription["kind"]) => boolean;
  toggle: (path: string, kind: DocSubscription["kind"]) => Promise<void>;
}

const DocSubscriptionsContext = createContext<DocSubscriptionsValue | null>(null);

export function useDocSubscriptions(): DocSubscriptionsValue {
  const value = useContext(DocSubscriptionsContext);
  if (!value) throw new Error("useDocSubscriptions needs a DocSubscriptionsProvider above it");
  return value;
}

/**
 * The caller's subscriptions for one project (JAVA-814), read once and kept in step with the live channel, so a
 * page's Watch button and a tree row's menu show the same truth. Personal: any member has them, a viewer too.
 */
export function DocSubscriptionsProvider({ projectId, repository, children }: { projectId: string; repository: BacklogRepository; children: ReactNode }) {
  const [subscriptions, setSubscriptions] = useState<DocSubscription[] | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const [tick, setTick] = useState(0);

  useEffect(() => {
    let cancelled = false;
    repository.listDocSubscriptions(projectId).then(
      (next) => !cancelled && setSubscriptions(next),
      () => undefined,
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, repository, tick]);

  // A moved or trashed page changes what a subscription points at: read again.
  useEffect(
    () =>
      repository.subscribe(projectId, (event) => {
        if (event.type === "doc.changed" || event.type === "stream.ready") setTick((n) => n + 1);
      }),
    [projectId, repository],
  );

  const isSubscribed = useCallback(
    (path: string, kind: DocSubscription["kind"]) => (subscriptions ?? []).some((entry) => entry.path === path && entry.kind === kind),
    [subscriptions],
  );

  // A click on a target already in flight is ignored, not queued: the first answer settles the state, and a second
  // request against the same row would race it.
  const inFlight = useRef(new Set<string>());

  const toggle = useCallback(
    async (path: string, kind: DocSubscription["kind"]) => {
      const key = `${kind}:${path}`;
      if (inFlight.current.has(key)) return;
      inFlight.current.add(key);
      const was = isSubscribed(path, kind);
      const before = subscriptions;
      setSubscriptions((list) =>
        was
          ? (list ?? []).filter((entry) => !(entry.path === path && entry.kind === kind))
          : [...(list ?? []), { kind, path, name: path, reason: "manual", createdAt: new Date().toISOString() }],
      );
      try {
        if (was) await repository.unsubscribeDoc(projectId, path, kind);
        else await repository.subscribeDoc(projectId, path, kind);
        setFailure(null);
      } catch (err) {
        setSubscriptions(before);
        setFailure(`Couldn't ${was ? "stop watching" : "watch"} ${path}: ${messageOf(err)}`);
      } finally {
        inFlight.current.delete(key);
        setTick((n) => n + 1);
      }
    },
    [isSubscribed, projectId, repository, subscriptions],
  );

  const value = useMemo<DocSubscriptionsValue>(() => ({ subscriptions, failure, isSubscribed, toggle }), [subscriptions, failure, isSubscribed, toggle]);
  return <DocSubscriptionsContext.Provider value={value}>{children}</DocSubscriptionsContext.Provider>;
}
