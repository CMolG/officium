"use client";

import { useCallback, useEffect, useRef, useState } from "react";

import type { InMemoryBacklogRepository } from "../../lib/backlog/memory-repository";
import { AGENT_STEPS } from "../theater/agent-steps";

export type ReplayPhase = "idle" | "playing" | "done";

/** The replay runs a little faster than the Theater's script: a visitor pressed the button. */
const PACE = 0.6;

/**
 * The demo's labeled replay: the Theater's agent steps (real repository writes, the calls an MCP
 * client causes), started by the visitor's click on the repository they are looking at. The phase
 * belongs to one repository, so a fresh one is "idle" again. With reduced motion the steps apply
 * back to back, with no pacing.
 */
export function useDemoReplay(repository: InMemoryBacklogRepository | null) {
  const [run, setRun] = useState<{ repository: InMemoryBacklogRepository; phase: ReplayPhase } | null>(null);
  const timers = useRef<number[]>([]);

  useEffect(() => {
    const pending = timers.current;
    return () => pending.forEach((timer) => window.clearTimeout(timer));
  }, []);

  const start = useCallback((target: InMemoryBacklogRepository, projectId: string) => {
    timers.current.forEach((timer) => window.clearTimeout(timer));
    timers.current = [];
    setRun({ repository: target, phase: "playing" });
    const ctx = { repository: target, projectId, state: {} };
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const base = AGENT_STEPS[0]?.at ?? 0;
    let chain = Promise.resolve();
    AGENT_STEPS.forEach((step, index) => {
      const delay = reduced ? 0 : (step.at - base) * PACE;
      timers.current.push(
        window.setTimeout(() => {
          chain = chain.then(async () => {
            await step.run(ctx);
            if (index === AGENT_STEPS.length - 1) setRun({ repository: target, phase: "done" });
          });
        }, delay),
      );
    });
  }, []);

  const phase: ReplayPhase = run && run.repository === repository ? run.phase : "idle";
  return { phase, start };
}
