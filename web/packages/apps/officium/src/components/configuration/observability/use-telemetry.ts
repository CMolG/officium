"use client";

import { useCallback, useEffect, useState } from "react";

import { messageOf } from "../../../lib/configuration/project-api";
import {
  deleteTelemetry,
  getTelemetry,
  setTelemetry,
  testTelemetry,
  type TelemetrySettings,
  type TelemetryTestResult,
} from "../../../lib/configuration/telemetry";

/** One `Name: value` per line; a line with no colon or no name is skipped, so the server only ever sees headers. */
export function parseHeaders(text: string): Record<string, string> {
  const headers: Record<string, string> = {};
  for (const line of text.split("\n")) {
    const at = line.indexOf(":");
    const name = at > 0 ? line.slice(0, at).trim() : "";
    if (name) headers[name] = line.slice(at + 1).trim();
  }
  return headers;
}

/** The trace export: read by the owner, saved, tested and turned off from one place. */
export function useTelemetry(projectId: string) {
  const [settings, setSettings] = useState<TelemetrySettings | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [test, setTest] = useState<TelemetryTestResult | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    getTelemetry(projectId).then(
      (value) => {
        if (cancelled) return;
        setSettings(value);
        setLoadError(null);
      },
      (err: unknown) => !cancelled && setLoadError(messageOf(err)),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, attempt]);

  /** Runs a write: clears the notes, adopts the new setting, and shows a refusal as the save error. */
  const run = useCallback(async (write: () => Promise<TelemetrySettings | null>, announce: boolean) => {
    setBusy(true);
    setSaved(false);
    setSaveError(null);
    setTest(null);
    try {
      const next = await write();
      if (next) setSettings(next);
      setSaved(announce);
    } catch (err) {
      setSaveError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }, []);

  return {
    settings,
    loadError,
    busy,
    saved,
    saveError,
    test,
    retry: () => setAttempt((n) => n + 1),
    /** `headers` undefined keeps the stored ones; `{}` clears them. */
    save: (endpoint: string, headers?: Record<string, string>) => run(() => setTelemetry(projectId, { endpoint, headers }), true),
    turnOff: () => run(() => deleteTelemetry(projectId), true),
    runTest: () =>
      run(async () => {
        setTest(await testTelemetry(projectId));
        return null;
      }, false),
  };
}
