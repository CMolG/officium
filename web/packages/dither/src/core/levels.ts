import type { CartesianGrid } from "./grid";

/*
 * levels.ts — where a data point becomes a rung of the ramp (Library 13).
 *
 * `quantize.ts` turns a coverage in [0, 1] into a level with the Bayer matrix: the right tool for
 * a smooth field, because the edge says how much is missing. This file is the other way the design
 * draws, the one the glyph ramp is FOR: every atom has a level of its own, 1 a trace, 2 some, 3 a
 * lot, 4 the peak, and the levels come from the data's quartiles, not from fixed numbers, so a
 * quiet week still has shape. The drawing is decoration; a sentence carries the numbers.
 */

/** A level: 0 draws nothing, 1 to 4 climb the ramp (dot, ring, cross, block). */
export type RampLevel = 0 | 1 | 2 | 3 | 4;

export type Quartiles = readonly [q1: number, q2: number, q3: number];

/** Linear-interpolated quantile of an ascending list (the usual "type 7"). */
function quantile(sorted: readonly number[], p: number): number {
  if (sorted.length === 0) return 0;
  const at = (sorted.length - 1) * p;
  const lower = Math.floor(at);
  const upper = Math.ceil(at);
  return sorted[lower]! + (sorted[upper]! - sorted[lower]!) * (at - lower);
}

/** The first, second and third quartile of the values above zero (zero is "none", not data). */
export function quartiles(values: readonly number[]): Quartiles {
  const sorted = values.filter((v) => v > 0).sort((a, b) => a - b);
  return [quantile(sorted, 0.25), quantile(sorted, 0.5), quantile(sorted, 0.75)];
}

/**
 * The rung of `value` against its data's quartiles: 0 for nothing, then 1 plus the quartiles it
 * rises above. A value equal to a quartile stays below it, so a constant series is all trace and
 * the peak is always something that stands out.
 */
export function quartileLevel(value: number, [q1, q2, q3]: Quartiles): RampLevel {
  if (!(value > 0)) return 0;
  return (1 + Number(value > q1) + Number(value > q2) + Number(value > q3)) as RampLevel;
}

/** The ramp's top rung: `quartileLevel`'s highest answer and the most a field may ask for. */
export const PEAK: RampLevel = 4;

/**
 * Bars drawn as atoms: `values` are in [0, 1], one per column, and a bar fills the cells from the
 * bottom up to its height. A cell's rung is its HEIGHT measured against the quartiles of all the
 * bars' heights, so a tall bar climbs through every rung and a week of short bars still reaches
 * the block; the cell at the top of a bar is one rung louder, the way the design caps a bar.
 */
export function barLevels(
  values: readonly number[],
  grid: CartesianGrid,
): (cx: number, cy: number) => RampLevel {
  const heights = values.map((v) => Math.round(Math.min(1, Math.max(0, v)) * grid.rows));
  const breaks = quartiles(heights);
  return (cx, cy) => {
    const height = heights[cx] ?? 0;
    const fromBottom = grid.rows - cy;
    if (fromBottom > height) return 0;
    const level = quartileLevel(fromBottom, breaks) || 1;
    return Math.min(PEAK, fromBottom === height ? level + 1 : level) as RampLevel;
  };
}

/** The design's grid step: 14 px on a large screen, 10 on a phone. */
export const DITHER_STEP = { large: 14, phone: 10 } as const;

/** Below this width (CSS px) the grid is the phone's. */
export const PHONE_MAX_WIDTH = 640;

export function ditherStep(viewportWidthPx: number): number {
  return viewportWidthPx < PHONE_MAX_WIDTH ? DITHER_STEP.phone : DITHER_STEP.large;
}
