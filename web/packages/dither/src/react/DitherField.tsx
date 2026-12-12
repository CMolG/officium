"use client";

import { useEffect, useRef, useState, useSyncExternalStore, type CSSProperties } from "react";

import {
  RING_FRAMES,
  RING_LOOP_MS,
  RING_STILL_FRAME,
  cartesianGrid,
  ditherStep,
  ringLevel,
  ringPhase,
  type RampLevel,
} from "../core";
import { DitherSvg } from "./DitherSvg";

/*
 * DitherField — rings that rise (Library 13). The website's hero and footer field, and Sonus's
 * night: the same atoms and the same travelling rings, in ink on Javadaba's paper or in the warm
 * ramp on a dark ground. Decoration, so it is `aria-hidden` and never says anything.
 *
 * It fills its (positioned) parent and anchors the grid to the bottom edge, where the rings start.
 * The cell is 14 px on a large screen and 10 on a phone (`step="auto"`); the grid is as many whole
 * cells as fit. It moves in 24 steps over three seconds, like the design's stepped frames, and it
 * is still when it should be: `paused` (the player stopped, the footer's "Pause animations",
 * hover or focus on its owner), `still` (low capability mode, decided by the caller), reduced
 * motion (one still frame), and a hidden tab. An offscreen field keeps its last frame.
 */
export interface DitherFieldProps {
  /** One color per rung, a trace to the peak: ink on paper, the warm ramp on night. */
  colors: readonly string[];
  /** A cell's side in CSS pixels; `"auto"` is 14 on a large screen and 10 on a phone. */
  step?: number | "auto";
  /** The loudest rung drawn. A footer never puts a block at full strength behind text: 3. */
  maxLevel?: RampLevel;
  /** Rings apart, in cells. */
  wavelength?: number;
  paused?: boolean;
  /** Draw the still frame and run no clock (low mode). */
  still?: boolean;
  className?: string;
  style?: CSSProperties;
}

const QUERY = "(prefers-reduced-motion: reduce)";

function subscribe(onChange: () => void) {
  const media = window.matchMedia(QUERY);
  media.addEventListener("change", onChange);
  return () => media.removeEventListener("change", onChange);
}

const reducedMotion = () => window.matchMedia(QUERY).matches;

interface Size {
  width: number;
  height: number;
}

export function DitherField({
  colors,
  step = "auto",
  maxLevel = 4,
  wavelength = 7,
  paused = false,
  still = false,
  className,
  style,
}: DitherFieldProps) {
  const host = useRef<HTMLDivElement>(null);
  const [size, setSize] = useState<Size | null>(null);
  const [frame, setFrame] = useState(RING_STILL_FRAME);
  const [nearViewport, setNearViewport] = useState(false);
  const reduced = useSyncExternalStore(subscribe, reducedMotion, () => true);
  const animated = !paused && !still && !reduced;

  useEffect(() => {
    const el = host.current;
    if (!el) return;
    const observer = new ResizeObserver(([entry]) => {
      const box = entry?.contentRect;
      if (box) setSize({ width: Math.floor(box.width), height: Math.floor(box.height) });
    });
    if (typeof IntersectionObserver === "undefined") {
      setNearViewport(true);
      observer.observe(el);
      return () => observer.disconnect();
    }
    const visibility = new IntersectionObserver(([entry]) => {
      setNearViewport(entry.isIntersecting);
      if (entry.isIntersecting) observer.observe(el);
      else observer.unobserve(el);
    }, { rootMargin: "160px" });
    visibility.observe(el);
    return () => {
      visibility.disconnect();
      observer.disconnect();
    };
  }, []);

  useEffect(() => {
    if (!animated || !nearViewport) return;
    const id = setInterval(() => {
      if (!document.hidden) setFrame((f) => (f + 1) % RING_FRAMES);
    }, RING_LOOP_MS / RING_FRAMES);
    return () => clearInterval(id);
  }, [animated, nearViewport]);

  const cell = step === "auto" ? ditherStep(size?.width ?? 1280) : step;
  const cols = size ? Math.floor(size.width / cell) : 0;
  const rows = size ? Math.floor(size.height / cell) : 0;
  const phase = ringPhase(animated ? frame : RING_STILL_FRAME);

  return (
    <div
      ref={host}
      aria-hidden="true"
      data-jd-component="DitherField"
      className={className}
      style={{ position: "absolute", inset: 0, pointerEvents: "none", overflow: "hidden", ...style }}
    >
      {cols > 0 && rows > 0 && (
        <DitherSvg
          decorative
          grid={cartesianGrid(cols, rows)}
          levelAt={(cx, cy) => ringLevel({ cols, rows, wavelength, maxLevel }, cx, cy, phase)}
          levels={5}
          colors={colors}
          style={{
            position: "absolute",
            bottom: 0,
            left: "50%",
            width: cols * cell,
            height: rows * cell,
            margin: 0,
            transform: "translateX(-50%)",
          }}
        />
      )}
    </div>
  );
}
