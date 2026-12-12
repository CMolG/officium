import type { RampLevel } from "./levels";

/*
 * rings.ts — the field that rises (Library 13, "Rings that rise").
 *
 * The website's hero and every footer draw rings that start under the bottom edge and rise,
 * thinning with distance: a sine of the distance minus time. Pure and deterministic like the rest
 * of the core: the level of a cell is a function of its place and of `phase`, a number in [0, 1)
 * that the emitter's clock advances. One full turn of the phase moves every ring exactly one
 * wavelength, so the loop closes with no jump.
 */

export interface RingsSpec {
  cols: number;
  rows: number;
  /** Wavelength in cells: the distance between two rings. */
  wavelength?: number;
  /** The loudest rung drawn. Footers cap it at 3: they never put a block at full strength behind text. */
  maxLevel?: RampLevel;
}

/** The rung each strength of a ring reaches, from the faintest dot to the block. */
const THRESHOLDS = [0.1, 0.25, 0.45, 0.7] as const;

/**
 * Level of cell `(cx, cy)` at `phase`. The rings are centered under the bottom edge, at the middle
 * of the field, and fade as they travel to the top.
 */
export function ringLevel(spec: RingsSpec, cx: number, cy: number, phase: number): RampLevel {
  const { cols, rows, wavelength = 7, maxLevel = 4 } = spec;
  const dx = cx - (cols - 1) / 2;
  // The center sits a wavelength under the last row, so the first ring is already rising at phase 0.
  const dy = cy - (rows - 1 + wavelength);
  const distance = Math.hypot(dx, dy);
  const reach = Math.hypot(cols / 2, rows + wavelength);
  const strength = Math.max(0, Math.sin(2 * Math.PI * (distance / wavelength - phase))) * (1 - distance / reach);
  let level = 0;
  for (const threshold of THRESHOLDS) if (strength > threshold) level += 1;
  return Math.min(level, maxLevel) as RampLevel;
}

/** The frames in one loop, and how long it takes (the design steps 24 frames over 3 seconds). */
export const RING_FRAMES = 24;
export const RING_LOOP_MS = 3000;

/** The phase of frame `frame`, wrapping. */
export function ringPhase(frame: number): number {
  return (((frame % RING_FRAMES) + RING_FRAMES) % RING_FRAMES) / RING_FRAMES;
}

/** The frame the still version shows (reduced motion, paused, low mode): a quarter in, rings spread. */
export const RING_STILL_FRAME = 6;
