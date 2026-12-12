"use client";

import { useCallback, useLayoutEffect, useRef, type RefObject } from "react";

const FLOOR_PX = 14;
const STEP_PX = 2;

/**
 * Shrinks a slide's text until it fits its screen (JAVA-808): from `base` down by 2 px to a 14 px floor, stopping at
 * the first size whose content no longer overflows. Below the floor the slide scrolls inside its own box, so text is
 * never clipped. The size is set on the slide element itself, so React never re-renders to fit. `refit` is for what
 * changes the height after paint (an image that finished loading).
 */
export function useFitSlide(base: number, slideKey: string): { box: RefObject<HTMLDivElement | null>; slide: RefObject<HTMLDivElement | null>; refit: () => void } {
  const box = useRef<HTMLDivElement>(null);
  const slide = useRef<HTMLDivElement>(null);

  const refit = useCallback(() => {
    const outer = box.current;
    const inner = slide.current;
    if (!outer || !inner) return;
    let size = base;
    inner.style.fontSize = `${size}px`;
    while (size > FLOOR_PX && outer.scrollHeight > outer.clientHeight) {
      size = Math.max(FLOOR_PX, size - STEP_PX);
      inner.style.fontSize = `${size}px`;
    }
  }, [base]);

  useLayoutEffect(refit, [refit, slideKey]);
  return { box, slide, refit };
}
