"use client";

import { useEffect, useRef, useState } from "react";
import { isHidden, onVisibilityChange } from "@javadaba/sdk/platform";

/** True while the snake cannot be seen (scrolled out of view, or the tab hidden): its animation pauses. */
export function useSnakePaused<T extends Element>() {
  const ref = useRef<T>(null);
  const [offscreen, setOffscreen] = useState(false);
  const [hidden, setHidden] = useState(() => isHidden());

  useEffect(() => onVisibilityChange(setHidden), []);
  useEffect(() => {
    const el = ref.current;
    if (!el || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver((entries) => {
      const last = entries.at(-1);
      if (last) setOffscreen(!last.isIntersecting);
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  return { ref, paused: offscreen || hidden };
}
