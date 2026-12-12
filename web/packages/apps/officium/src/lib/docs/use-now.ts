"use client";

import { useEffect, useState } from "react";
import { isHidden, onVisibilityChange } from "@javadaba/sdk/platform";

/** Moves the clock and refreshes its optional data source on each visible tick and on return. */
export function useNow(everyMs: number, onTick?: () => void): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    let timer: ReturnType<typeof setInterval> | null = null;
    const tick = () => {
      setNow(Date.now());
      onTick?.();
    };
    const start = () => {
      tick();
      timer ??= setInterval(tick, everyMs);
    };
    const stop = () => {
      if (timer !== null) clearInterval(timer);
      timer = null;
    };
    if (!isHidden()) start();
    const off = onVisibilityChange((hidden) => (hidden ? stop() : start()));
    return () => {
      stop();
      off();
    };
  }, [everyMs, onTick]);
  return now;
}
