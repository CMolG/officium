"use client";

import { createContext, useContext, useEffect, useState } from "react";
import { prefersReducedMotion } from "@javadaba/sdk/platform";
import type { TheaterContextValue, TheaterSceneInfo } from "../types";

export const TheaterContext = createContext<TheaterContextValue | null>(null);
export const SceneContext = createContext<TheaterSceneInfo | null>(null);

export function useTheater(): TheaterContextValue {
  const ctx = useContext(TheaterContext);
  if (!ctx) throw new Error("useTheater() must be used inside <Theater.Root>.");
  return ctx;
}

export function useTheaterScene(): TheaterSceneInfo | null {
  return useContext(SceneContext);
}

const SCENE_TICK_MS = 150;

/** A paused scene holds its step. A still preview shows the finished scene. */
export function useSceneProgress(durationMs: number, stepCount: number): number {
  const scene = useTheaterScene();
  const [elapsedMs, setElapsedMs] = useState(0);
  const playbackPass = scene?.pass;
  const playing = scene?.playing ?? false;
  const readElapsed = scene?.getElapsed;

  useEffect(() => {
    if (!playing || !readElapsed) return;
    const intervalId = setInterval(() => setElapsedMs(readElapsed()), SCENE_TICK_MS);
    return () => clearInterval(intervalId);
  }, [playing, readElapsed, playbackPass]);

  if (!scene || prefersReducedMotion()) return stepCount;
  return Math.min(stepCount, Math.floor((elapsedMs / durationMs) * (stepCount + 1)));
}
