"use client";

import { startTransition, useCallback, useEffect, useState } from "react";
import {
  DEVELOPING_STAGES,
  DEVELOPING_STILL_STAGE,
  UNIT,
  cartesianGrid,
  decodeDither,
  developingFrame,
  developingGrid,
  developingLevel,
  type DevelopingStage,
} from "@javadaba/dither/core";
import { DitherSvg } from "@javadaba/dither/react";

import { useVisualPerformance } from "../hooks/use-visual-performance";
import { cn } from "../lib/cn";

import { DEVELOPING_STEP_MS, type DevelopingImageProps } from "./developing-image.shared";

export { DEVELOPING_STEP_MS };

const onSight = new WeakMap<Element, () => void>();
let visibilityObserver: IntersectionObserver | undefined;

function whenVisible(element: Element, draw: () => void) {
  if (typeof IntersectionObserver === "undefined") {
    draw();
    return undefined;
  }
  visibilityObserver ??= new IntersectionObserver((entries, observer) => {
    for (const { target, isIntersecting } of entries) {
      if (!isIntersecting) continue;
      observer.unobserve(target);
      onSight.get(target)?.();
      onSight.delete(target);
    }
  });
  const observer = visibilityObserver;
  onSight.set(element, draw);
  observer.observe(element);
  return () => {
    observer.unobserve(element);
    onSight.delete(element);
  };
}

/*
 * DevelopingImage (JAVA-2418, board 13.02): what a photo shows while its real picture loads. The
 * server keeps a dither of under 300 bytes per photo; this draws it in the photo's own proportions and
 * steps it up, then the picture itself covers it. It fills its parent and holds the photo's aspect
 * ratio, so nothing moves when the picture arrives. Under reduced motion or the low visual mode it
 * draws one still stage and sets no timer. The ink is the text color of whoever mounts it.
 */
export function DevelopingImage({ dither, aspectRatio, className, fallback = null }: DevelopingImageProps) {
  const picture = decodeDither(dither);
  const { mode, prefersReducedMotion } = useVisualPerformance();
  const still = prefersReducedMotion || mode === "low";
  const [visible, setVisible] = useState(false);
  const [reached, setReached] = useState<DevelopingStage>(0);
  // Start loading the real images before drawing a page of SVGs that may never enter the viewport.
  const observe = useCallback((element: HTMLSpanElement | null) => {
    if (element && !visible) return whenVisible(element, () => startTransition(() => setVisible(true)));
  }, [visible]);
  useEffect(() => {
    if (still || !visible) return undefined;
    const timers = ([1, 2] as const).map((stage) => setTimeout(() => {
      startTransition(() => setReached(stage));
    }, DEVELOPING_STEP_MS[stage]));
    return () => timers.forEach(clearTimeout);
  }, [still, visible]);

  if (!picture) return fallback;
  const stage = still ? DEVELOPING_STILL_STAGE : reached;
  const frame = developingFrame(picture, stage, aspectRatio);
  const ratio = frame.width / frame.height;
  const { cols, rows } = developingGrid(picture, stage, ratio);
  return (
    <span ref={observe} aria-hidden="true" data-stage={visible ? stage : undefined} className={cn("flex size-full flex-row items-center justify-center overflow-hidden", className)}>
      {visible && (
        <span className="block w-full" style={{ aspectRatio: ratio }}>
          <DitherSvg
            decorative
            grid={cartesianGrid(cols, rows)}
            viewport={{ x: frame.x * UNIT, y: frame.y * UNIT, width: frame.width * UNIT, height: frame.height * UNIT }}
            levels={DEVELOPING_STAGES[stage].levels}
            levelAt={(cx, cy) => developingLevel(picture, stage, cx, cy, ratio)}
            className="m-0 size-full"
          />
        </span>
      )}
    </span>
  );
}
