import type { ReactNode } from "react";

import {
  UNIT,
  cartesianCells,
  glyphSubpath,
  polarCells,
  polarSectors,
  quantizeCell,
  type BayerOrder,
  type CartesianGrid,
  type GlyphRamp,
  type PolarGrid,
  type ScalarField,
} from "../core";

/*
 * The DOM-free half of the emitter (JAVA-107): which atoms a grid turns into, as one SVG path per
 * rung of the ramp, in integer cell units. `DitherSvg.tsx` (web, `<svg>`) and `DitherSvg.native.tsx`
 * (Android, react-native-svg) both draw these strings, so the two platforms cannot disagree on a
 * single atom. Nothing here touches the DOM.
 */

/** Level of a cell, 0 off and 1 to `levels - 1` up the ramp: the data's own rung, no Bayer spread. */
export type LevelAt = (cx: number, cy: number) => number;

/**
 * Where the atoms come from: a scalar field the Bayer matrix quantizes (a smooth chart whose edge
 * carries information), or the rung of every cell given directly (bars by quartile, a ring field).
 */
export type DitherSource =
  | {
      /** The scalar field: `(cx, cy) => [0, 1]`. */
      field: ScalarField;
      levelAt?: undefined;
      order?: BayerOrder;
    }
  | { levelAt: LevelAt; field?: undefined; order?: undefined };

/**
 * No dither without its sentence (Library 13): the drawing is hidden from assistive tech, so what
 * it says goes beside it. `caption` is a visible caption, `semantics` is anything else that
 * carries the numbers (a table, a visually hidden sentence), and `decorative` is the one honest way
 * to say a field says nothing (a background, a footer's rings).
 */
export type DitherDescription =
  | { semantics: ReactNode; caption?: ReactNode; decorative?: undefined }
  | { caption: ReactNode; semantics?: ReactNode; decorative?: undefined }
  | { decorative: true; semantics?: undefined; caption?: undefined };

/** The viewBox's width and height, in cell units times `UNIT`. */
export function gridSize(grid: CartesianGrid | PolarGrid): { width: number; height: number } {
  return grid.kind === "cartesian"
    ? { width: grid.cols * UNIT, height: grid.rows * UNIT }
    : { width: grid.rings * 2 * UNIT, height: grid.rings * 2 * UNIT };
}

/** Accumulates, per level, the path of every atom that reaches it. */
export function levelPaths(
  grid: CartesianGrid | PolarGrid,
  levelAt: LevelAt,
  levels: number,
  ramp: GlyphRamp,
): string[] {
  const steps = Math.max(2, levels) - 1;
  const paths: string[] = new Array(steps).fill("");

  const cells = grid.kind === "cartesian" ? cartesianCells(grid) : polarCells(grid);

  for (const { cx, cy } of cells) {
    const level = Math.min(steps, Math.round(levelAt(cx, cy)));
    if (level <= 0) continue;
    const [x, y] = cellOrigin(grid, cx, cy);
    paths[level - 1] += glyphSubpath(rampGlyph(ramp, level, steps), x, y);
  }

  return paths;
}

/** The same, quantizing a scalar field with the Bayer matrix. */
export function ditherPaths(
  grid: CartesianGrid | PolarGrid,
  field: ScalarField,
  levels: number,
  order: BayerOrder,
  ramp: GlyphRamp,
): string[] {
  return levelPaths(grid, (cx, cy) => quantizeCell(field(cx, cy), cx, cy, levels, order), levels, ramp);
}

/**
 * Top-left corner of the cell, in user units and **an integer**.
 *
 * In the polar grid the cell isn't a rectangle, but the atom is: it's placed at the sector's
 * center, rounded to an integer. Rounding here is what keeps the L0 promise — the system's only
 * rounding, and it's in the emitter, which is its rightful place.
 */
function cellOrigin(grid: CartesianGrid | PolarGrid, cx: number, cy: number): [number, number] {
  if (grid.kind === "cartesian") return [cx * UNIT, cy * UNIT];

  const sectors = polarSectors(grid, cy);
  const angle = ((cx + 0.5) / sectors) * Math.PI * 2 - Math.PI / 2;
  // Radius of the ring's center, in cell units from the canvas's center.
  const radius = (cy + 0.5) * UNIT;
  const center = grid.rings * UNIT;
  return [Math.round(center + radius * Math.cos(angle)) - UNIT / 2, Math.round(center + radius * Math.sin(angle)) - UNIT / 2];
}

/**
 * Distributes the levels across the ramp's rungs. With `levels = 2` there's only one level that's
 * on and it gets the fullest rung: a bar is solid ink, not a dot.
 */
function rampGlyph(ramp: GlyphRamp, level: number, steps: number): GlyphRamp[number] {
  const last = ramp[ramp.length - 1] ?? "block";
  if (steps <= 1) return last;
  const index = Math.min(ramp.length - 1, Math.round(((level - 1) / (steps - 1)) * (ramp.length - 1)));
  return ramp[index] ?? last;
}
