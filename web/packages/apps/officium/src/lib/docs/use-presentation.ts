"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import {
  enterFullscreen,
  exitFullscreen,
  fullscreenState,
  keepAwake,
  onFullscreenChange,
  onKeyDown,
  onViewportResize,
  viewportSize,
} from "@javadaba/sdk/platform";

import { presentActionFor } from "./doc-shortcuts";

const SWIPE_PX = 48;

/** The text size that fills the screen it is shown on: a phone and a projector both read it from the back row. */
function fontSizeFor(width: number): number {
  return Math.min(40, Math.max(16, Math.round(width / 32)));
}

/**
 * A page presented slide by slide (JAVA-808): the slide shown, the keys that move it, full screen where the
 * browser has it, and the screen kept on for as long as it runs. Closing it releases all three.
 */
export function usePresentation(count: number) {
  const [index, setIndex] = useState(0);
  const [fullscreen, setFullscreen] = useState(fullscreenState());
  const [fontSize, setFontSize] = useState(() => fontSizeFor(viewportSize()?.w ?? 1024));
  const swipeFrom = useRef<number | null>(null);
  const last = Math.max(0, count - 1);

  const toggleFullscreen = useCallback(() => {
    if (fullscreenState() === "on") exitFullscreen();
    else void enterFullscreen();
  }, []);

  const go = useCallback((to: number) => setIndex(Math.min(last, Math.max(0, to))), [last]);

  useEffect(() => {
    void enterFullscreen();
    const stopAwake = keepAwake();
    const stopFullscreen = onFullscreenChange(() => setFullscreen(fullscreenState()));
    const stopResize = onViewportResize(() => setFontSize(fontSizeFor(viewportSize()?.w ?? 1024)));
    return () => {
      stopAwake();
      stopFullscreen();
      stopResize();
      exitFullscreen();
    };
  }, []);

  useEffect(
    () =>
      onKeyDown((event) => {
        if (event.altKey || event.ctrlKey || event.metaKey) return;
        // A focused button keeps its own Space and Enter: the key presses it.
        const onButton = event.target instanceof HTMLElement && event.target.closest("button") !== null;
        if (onButton && (event.key === " " || event.key === "Enter")) return;
        const action = presentActionFor(event);
        // Escape belongs to the dialog, which closes the presentation.
        if (action === null || action === "exit") return;
        if (action === "next") setIndex((i) => Math.min(last, i + 1));
        else if (action === "previous") setIndex((i) => Math.max(0, i - 1));
        else if (action === "first") setIndex(0);
        else if (action === "last") setIndex(last);
        else toggleFullscreen();
        event.preventDefault();
      }),
    [last, toggleFullscreen],
  );

  const swipe = {
    onPointerDown: (event: { clientX: number }) => {
      swipeFrom.current = event.clientX;
    },
    onPointerUp: (event: { clientX: number }) => {
      const from = swipeFrom.current;
      swipeFrom.current = null;
      if (from === null) return;
      const moved = event.clientX - from;
      if (moved <= -SWIPE_PX) setIndex((i) => Math.min(last, i + 1));
      else if (moved >= SWIPE_PX) setIndex((i) => Math.max(0, i - 1));
    },
  };

  return { index: Math.min(index, last), go, fullscreen, toggleFullscreen, fontSize, swipe };
}
