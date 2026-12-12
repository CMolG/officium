"use client";

import { useEffect } from "react";
import { apiUrl, onPresenceChange, presenceState } from "@javadaba/sdk/platform";

import { usesMemoryBackend } from "../backlog/backend-scope";
import { deviceId, deviceLabel, newTab, onPageHide, onPageShow, recordBeat, sendClose, tabId } from "./presence-env";

/** The server counts a tab open for 150 s after its last beat: one a minute leaves room for a missed one. */
const BEAT_EVERY_MS = 60_000;

/**
 * Tells the account's agents whether this tab has Officium open (JAVA-1144, JAVA-1148): a beat on every
 * visibility or focus change and every minute while open, and a close beat on `pagehide`. Each tab
 * beats under its own id, so two tabs of one browser never overwrite each other. Mounted only for a
 * signed-in person, so an anonymous visitor never writes a row.
 */
export function usePresenceBeacon(): void {
  useEffect(() => {
    const device = deviceId();
    const label = deviceLabel();
    const url = () => apiUrl(`/api/officium/v1/presence/${device}?tab=${tabId()}`);
    const closeUrl = () => apiUrl(`/api/officium/v1/presence/${device}/close?tab=${tabId()}`);

    const beat = () => {
      const { visible, focused } = presenceState();
      if (usesMemoryBackend()) {
        recordBeat({ kind: "beat", visible, focused, tab: tabId() });
        return;
      }
      void fetch(url(), {
        method: "PUT",
        credentials: "include",
        keepalive: true,
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ visible, focused, label }),
      }).catch(() => {
        // The next beat says it again; a failed one never needs to reach the person.
      });
    };
    const close = () => {
      if (usesMemoryBackend()) recordBeat({ kind: "close", tab: tabId() });
      else sendClose(closeUrl());
    };
    const restore = () => {
      newTab();
      beat();
    };

    beat();
    const timer = setInterval(beat, BEAT_EVERY_MS);
    const stopChange = onPresenceChange(beat);
    const stopHide = onPageHide(close);
    const stopShow = onPageShow(restore);
    return () => {
      clearInterval(timer);
      stopChange();
      stopHide();
      stopShow();
    };
  }, []);
}
