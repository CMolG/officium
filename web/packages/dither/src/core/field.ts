import type { CartesianGrid, PolarGrid } from "./grid";
import { polarSectors } from "./grid";

/*
 * field.ts — L1, the scalar field. Where the data turns into coverage.
 *
 * The system's thesis is that **the data never passes through an intermediate curve**:
 *
 *     data → field f(cell) → [0,1] → threshold quantization → atoms → emitter
 *
 * A conventional bar chart turns the data into a rectangle and then rasterizes the rectangle. Here
 * there's no rectangle: there's a function that, for each cell, says how much of that cell the data
 * covers. What gets drawn is that function's quantization.
 *
 * The difference shows at the edge. A rasterized rectangle has a hard edge that falls wherever it
 * falls; a field quantized by Bayer spreads the step across the edge cells, so **the edge says how
 * much the data is missing to fill the next cell**. Quantization stops being loss and becomes
 * information.
 *
 * A field is `(cx, cy) => number` in `[0, 1]`. Pure, deterministic, DOM-free.
 */

/** A scalar field over the grid. Returns coverage in `[0, 1]`. */
export type ScalarField = (cx: number, cy: number) => number;

const clamp01 = (v: number): number => (v < 0 ? 0 : v > 1 ? 1 : v);

/**
 * Vertical bars. `values` in `[0, 1]`, one per column of the grid.
 *
 * Row 0 is the TOP one, so height is measured from the bottom: cell `cy` is covered if the value
 * exceeds its height fraction. The edge's coverage is the fraction of that cell the value fills
 * —neither 0 nor 1—, and that's what Bayer spreads.
 */
export function barsField(values: readonly number[], grid: CartesianGrid): ScalarField {
  return (cx, cy) => {
    const value = values[cx];
    if (value === undefined) return 0;
    // Cell height measured from the bottom, in row units.
    const fromBottom = grid.rows - 1 - cy;
    return clamp01(clamp01(value) * grid.rows - fromBottom);
  };
}

/**
 * Area under a series. Same as `barsField` but interpolating between points, so the silhouette is
 * continuous instead of stepped by column.
 *
 * The interpolation is LINEAR on purpose: a spline would introduce overshoot the data doesn't have,
 * and here the edge already carries its own information in Bayer's spread.
 */
export function areaField(values: readonly number[], grid: CartesianGrid): ScalarField {
  if (values.length === 0) return () => 0;

  return (cx, cy) => {
    // Position of the point within the series, in index units.
    const t = values.length === 1 ? 0 : (cx / Math.max(1, grid.cols - 1)) * (values.length - 1);
    const i = Math.min(values.length - 1, Math.floor(t));
    const j = Math.min(values.length - 1, i + 1);
    const frac = t - i;
    const value = clamp01(values[i]!) * (1 - frac) + clamp01(values[j]!) * frac;
    const fromBottom = grid.rows - 1 - cy;
    return clamp01(value * grid.rows - fromBottom);
  };
}

/**
 * Radial field built from lobes: `lobes[k]` is the radius, in `[0, 1]`, at angle `k / lobes.length`
 * of the turn. Between lobes it interpolates linearly and **circularly** (the last one links back
 * to the first).
 *
 * It's the natural input for a cognitive signature —Aura's `blobValuesFromSeed`'s 16 lobes are
 * exactly this— and for any radar chart. The cell's coverage is how much of the ring falls within
 * the lobe's radius at that angle, so the shape's edge once again carries the step's information.
 *
 * `inner` leaves a central gap: the minimum radius, in `[0, 1)`. Without it, the inner rings are
 * always full and say nothing.
 */
export function radialField(
  lobes: readonly number[],
  grid: PolarGrid,
  inner = 0,
): ScalarField {
  if (lobes.length === 0) return () => 0;
  const floor = clamp01(inner);

  return (cx, cy) => {
    const sectors = polarSectors(grid, cy);
    // Angle of the sector's center, as a fraction of a turn in [0, 1).
    const turn = (cx + 0.5) / sectors;
    const t = turn * lobes.length;
    const i = Math.floor(t) % lobes.length;
    const j = (i + 1) % lobes.length;
    const frac = t - Math.floor(t);
    const lobe = clamp01(lobes[i]!) * (1 - frac) + clamp01(lobes[j]!) * frac;

    // Radius of the ring's OUTER EDGE, in [0, 1].
    const radius = (cy + 1) / grid.rings;
    if (radius <= floor) return 1;

    const target = floor + lobe * (1 - floor);
    // Coverage: how much of this ring falls within the target radius.
    return clamp01((target - radius) * grid.rings + 1);
  };
}

/**
 * Scatter: counts how many points fall in each cell and normalizes it against the most populated
 * cell.
 *
 * **A declared collision policy**, which is what makes it honest: two points in the same cell don't
 * cover each other or get displaced — they raise the cell's level, and with more than two levels
 * that reads on the glyph ramp (`·` → `∘` → `+` → `■`). The chart says "there's more than one here"
 * instead of pretending there's one.
 */
export function scatterField(
  points: readonly { x: number; y: number }[],
  grid: CartesianGrid,
): ScalarField {
  const counts = new Map<number, number>();
  let peak = 0;

  for (const point of points) {
    const cx = Math.min(grid.cols - 1, Math.max(0, Math.floor(clamp01(point.x) * grid.cols)));
    // `y` arrives in data coordinates (0 at the bottom) and row 0 is the top one.
    const cy = Math.min(grid.rows - 1, Math.max(0, Math.floor((1 - clamp01(point.y)) * grid.rows)));
    const key = cy * grid.cols + cx;
    const next = (counts.get(key) ?? 0) + 1;
    counts.set(key, next);
    if (next > peak) peak = next;
  }

  if (peak === 0) return () => 0;
  return (cx, cy) => (counts.get(cy * grid.cols + cx) ?? 0) / peak;
}
