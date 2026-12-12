import { bayerThreshold, type BayerOrder } from "./bayer";

/*
 * quantize.ts — from coverage to atom level, and the accounting of what gets lost.
 *
 * ## The honesty of the data
 *
 * Quantizing means **the drawn height ≠ the real value**. A bar of 0.37 out of 10 cells draws 4
 * (0.40) or 3 (0.30), never 0.37. That's not a flaw to hide: it's what separates a charting library
 * from an aesthetic one. That's why the error gets **exposed** (`quantizationError`) instead of
 * staying hidden inside, and why whoever paints axes has to snap them to the grid and not the other
 * way around.
 */

/** An atom level: 0 = off, `levels − 1` = full. */
export type AtomLevel = number;

/**
 * Level of cell `(cx, cy)` for a coverage in `[0, 1]`.
 *
 * It's exactly `dither-gl.ts`'s shader quantization (`floor(v * (levels−1) + threshold)`), with the
 * cell's Bayer threshold. With `levels = 2` the result is binary —on or off—, which is the case for
 * a bar or an area; with more levels, the glyph ramp.
 */
export function quantizeCell(
  coverage: number,
  cx: number,
  cy: number,
  levels = 2,
  order: BayerOrder = 8,
): AtomLevel {
  const steps = Math.max(2, levels) - 1;
  const v = coverage < 0 ? 0 : coverage > 1 ? 1 : coverage;
  const level = Math.floor(v * steps + bayerThreshold(cx, cy, order));
  return level < 0 ? 0 : level > steps ? steps : level;
}

/** What the grid was able to draw versus what it was asked to draw. */
export interface QuantizationError {
  /** El valor real, en `[0, 1]`. */
  requested: number;
  /** What the grid actually represents, in `[0, 1]`. */
  drawn: number;
  /** `drawn − requested`. Positive = the grid overstates; negative = it falls short. */
  error: number;
  /** The grid's step: no value can be represented any finer than this. */
  step: number;
}

/**
 * The quantization error of a value over a grid of `cells` cells.
 *
 * It's meant so that whoever paints the chart can show it —in a `title`, in the parallel
 * accessibility table, in a development warning— instead of letting people believe the bar measures
 * exactly what the data says.
 */
export function quantizationError(value: number, cells: number): QuantizationError {
  const total = Math.max(1, Math.floor(cells));
  const requested = value < 0 ? 0 : value > 1 ? 1 : value;
  const step = 1 / total;
  const drawn = Math.round(requested * total) / total;
  return { requested, drawn, error: drawn - requested, step };
}

/**
 * Snaps an axis maximum to the grid: returns the smallest ceiling that's an exact multiple of the
 * step and isn't below the data.
 *
 * It's the half that gets forgotten. Quantizing the data and leaving the axis free produces a chart
 * whose marks don't land on any cell, and then the grid looks decorative. **The axis snaps to the
 * grid, not the grid to the axis.**
 */
export function snapAxisMax(max: number, cells: number): number {
  const total = Math.max(1, Math.floor(cells));
  if (max <= 0) return 0;
  const step = max / total;
  const magnitude = 10 ** Math.floor(Math.log10(step));
  const nice = [1, 2, 2.5, 5, 10].find((m) => m * magnitude >= step) ?? 10;
  return nice * magnitude * total;
}
