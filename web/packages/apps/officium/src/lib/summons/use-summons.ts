"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { isHidden, onPresenceChange, onVisibilityChange, presenceState } from "@javadaba/sdk/platform";
import { usePathname } from "@javadaba/ui/navigation";

import { usesMemoryBackend } from "../backlog/backend-scope";
import { apiSummonsClient } from "./summons-api";
import { createMemorySummonsClient } from "./summons-memory";
import { pickSummons, projectIdOf, type Summons, type SummonsClient } from "./summons";

let memoryClient: SummonsClient | null = null;

function client(): SummonsClient {
  if (!usesMemoryBackend()) return apiSummonsClient;
  memoryClient ??= createMemorySummonsClient();
  return memoryClient;
}

export interface SummonsState {
  /** The round whose items show now (the open project's, or the one a link named), or null. */
  shown: Summons | null;
  /** Every other pending round: one cue each, never its items (JAVA-1533). */
  elsewhere: Summons[];
  failed: boolean;
  refresh: () => void;
  later: (summons: Summons) => void;
}

const POLL_PENDING_MS = 60_000;

const roundKey = (s: Summons) => `${s.id}:${s.round}`;

/**
 * What the summons host needs (JAVA-1145, JAVA-1624, JAVA-1533): the account's open summons, read again
 * when the server says one changed (the `summons` frame, or the stream reopening) and when the tab is
 * looked at again (a hidden tab has no stream). Items show only for the project in the address; the
 * other rounds come back as `elsewhere`. `named` is the summons a link opened: it shows even snoozed,
 * wherever it lands. Shown and seen are posted only for the round whose items are on screen.
 */
export function useSummons(named: string | null): SummonsState {
  const projectId = projectIdOf(usePathname());
  const [read, setRead] = useState<{ all: Summons[]; at: number }>({ all: [], at: 0 });
  const [failed, setFailed] = useState(false);
  const [snoozedLocally, setSnoozedLocally] = useState<Set<string>>(() => new Set());
  const latest = useRef(0);
  const reported = useRef<string | null>(null);
  const seenReported = useRef<string | null>(null);

  const refresh = useCallback(() => {
    const ticket = ++latest.current;
    client()
      .list()
      .then((next) => {
        if (ticket !== latest.current) return;
        setRead({ all: next, at: Date.now() });
        setFailed(false);
      })
      .catch(() => {
        if (ticket === latest.current) setFailed(true);
      });
  }, []);

  useEffect(() => {
    queueMicrotask(refresh);
    const stopStream = client().subscribe(refresh);
    const stopVisible = onVisibilityChange((hidden) => {
      if (!hidden) refresh();
    });
    return () => {
      stopStream();
      stopVisible();
    };
  }, [refresh]);

  // The server closes a round whose autoloop stopped, and a close has no push when it is found on a read
  // (JAVA-1534): while one is pending, read again every minute, as often as the agent asks.
  const anyPending = read.all.length > 0;
  useEffect(() => {
    if (!anyPending) return;
    const timer = setInterval(() => {
      if (!isHidden()) refresh();
    }, POLL_PENDING_MS);
    return () => clearInterval(timer);
  }, [anyPending, refresh]);

  // A round the person snoozed here stays hidden until the server starts another (new id or round).
  const pick = useMemo(() => {
    const visible = read.all.filter((s) => !snoozedLocally.has(roundKey(s)));
    return pickSummons(visible, read.at, named, projectId);
  }, [read, snoozedLocally, named, projectId]);
  const shown = pick.here;
  const key = shown ? roundKey(shown) : null;

  useEffect(() => {
    if (!shown || key === null) return;
    const post = (seen: boolean) => {
      void client().shown(shown.id, seen).catch(() => {
        // Seen is history: a missed post never gets in the way of answering.
      });
    };
    const isSeen = ({ visible, focused }: { visible: boolean; focused: boolean }) => visible && focused;
    if (reported.current !== key) {
      reported.current = key;
      seenReported.current = isSeen(presenceState()) ? key : null;
      post(seenReported.current === key);
    }
    if (seenReported.current === key) return;
    // A round pushed to a background tab is shown hidden: it is seen once the person looks at it.
    return onPresenceChange((state) => {
      if (!isSeen(state) || seenReported.current === key) return;
      seenReported.current = key;
      post(true);
    });
  }, [shown, key]);

  const later = useCallback((summons: Summons) => {
    setSnoozedLocally((current) => new Set(current).add(roundKey(summons)));
    void client().snooze(summons.id).catch(() => {
      // The toasts are already gone here; the server asks again at its next round either way.
    });
  }, []);

  return { shown, elsewhere: pick.elsewhere, failed, refresh, later };
}
