import { MIN_CELL_PX, legibleCellCount } from "./glyph";

/*
 * grid.ts — L0, the grid. The whole system works here, and here everything is an integer.
 *
 * ## The rule that makes the library SSR-able
 *
 * **The system works in CELL space (integers). The pixel only shows up in the emitter.** In the
 * original proposal this was an elegance; in this workspace it's a hard requirement, and it has two
 * scars that prove it:
 *
 * Next's server rendering truncates the `float` in a style or an attribute to ~6 significant
 * figures and the client uses full precision. That difference alone triggers a hydration mismatch,
 * and it's hand-patched twice in the tree — `DoodleArt.quant` and `FloatingLayer.quant`, each with
 * its own comment—. An emitter with thousands of atoms with decimal coordinates would be the worst
 * possible case of that problem.
 *
 * With integer coordinates the problem **doesn't exist**: an integer serializes the same on both
 * sides. There's nothing to quantize by hand or remember to do.
 *
 * ## Two grids
 *
 * `cartesian` for bars, areas, lines, and scatter. `polar` for sectors and for any radial field —
 * which is the case for `StatBlob`, the first consumer.
 *
 * ## Two more things a grid can be asked, both about pixels the core still never touches
 *
 * The core stays DOM-free — it never reads a `getBoundingClientRect` — but a caller who already
 * KNOWS the physical size a grid will render at (a fixed `size` prop, a bar's fixed height) can
 * hand that number in as a plain argument, which is still just arithmetic, not DOM access. Two
 * unrelated rules live on that number, and JDB-042 § E asks for both:
 *
 *  - **Legibility** (`polarGrid`'s `diameterPx`, `glyph.ts`'s `legibleCellCount`): a cell below
 *    `MIN_CELL_PX` can't show its ramp glyph, so the cell COUNT shrinks until it can.
 *  - **Moiré** (`snapToCellSize`, `cartesianGridForLayout`): a layout that doesn't divide evenly
 *    by the cell size gets a fractional last cell, which is a seam, not a rounding curiosity —
 *    so the used span shrinks to the last whole cell instead, and the leftover is reported.
 *
 * Both shrink toward the SAME terminal state — an empty axis, `cells: 0` — for the same reason:
 * a caller checking "did I get anything" shouldn't need a different test per rule.
 *
 * Moiré snapping is cartesian only. A polar atom sits at its sector's center rounded to a user unit,
 * not on a lattice, so a whole number of pixels per cell would not give every atom the same phase
 * anyway. The polar grid gets the legibility rule (`diameterPx`) and nothing else.
 */

/** A grid cell. Integers, always. */
export interface Cell {
  /** Column, or sector within the ring in the polar grid. */
  cx: number;
  /** Row, or ring in the polar grid. */
  cy: number;
}

/* ── Cartesian grid ───────────────────────────────────────────────────────────────── */

export interface CartesianGrid {
  kind: "cartesian";
  cols: number;
  rows: number;
  /** `false` when a cell-size rule (see the header above) had to shrink this grid. */
  legible: boolean;
}

export function cartesianGrid(cols: number, rows: number): CartesianGrid {
  return {
    kind: "cartesian",
    cols: Math.max(1, Math.floor(cols)),
    rows: Math.max(1, Math.floor(rows)),
    // Unconstrained: no physical size was given, so there's nothing to have failed against.
    legible: true,
  };
}

/** Walks the grid top to bottom and left to right. Stable order. */
export function* cartesianCells(grid: CartesianGrid): Generator<Cell> {
  for (let cy = 0; cy < grid.rows; cy += 1) {
    for (let cx = 0; cx < grid.cols; cx += 1) {
      yield { cx, cy };
    }
  }
}

/* ── Polar grid ───────────────────────────────────────────────────────────────────── */

/**
 * In a polar grid the outer rings are longer than the inner ones. If they all carry the same number
 * of sectors, **the outer cells are bigger** and the chart lies about the proportions: an outer
 * sector takes up more area than an inner one with the same value.
 *
 * Hence there are TWO parameters and not one, which is the correction card JDB-042 § E explicitly
 * demands:
 *
 *  - `sectorsPerUnit` fixes the **areal compensation**, which is geometry and isn't up for debate:
 *    ring `r`'s area grows as `(2r + 1)`, so its sectors have to grow the same way so the cell
 *    measures the same across every ring.
 *  - `densityRamp` is the **aesthetic ramp** that goes ON TOP — the "increasing density from inside
 *    out" from the request. `1` disables it.
 *
 * Mixing them into a single number is exactly how you build a pretty chart that lies. Kept apart,
 * you can ask for an honest chart (`densityRamp: 1`) or a decorative signature, and you know which
 * one you're asking for.
 */
export interface PolarGrid {
  kind: "polar";
  rings: number;
  sectorsPerUnit: number;
  densityRamp: number;
  /** `false` when `diameterPx` had to shrink `rings` to stay legible. */
  legible: boolean;
}

export interface PolarGridSpec {
  rings: number;
  /** Sectors per unit of radius. Ring 0 will have `round(sectorsPerUnit)`. */
  sectorsPerUnit?: number;
  /** Aesthetic ramp per ring. 1 = constant areal density (honest). */
  densityRamp?: number;
  /**
   * The diameter, in CSS pixels, this grid will actually render at (`StatBlob`'s `size`,
   * for instance). When given, `rings` is clamped so each ring's radial thickness stays
   * `>= MIN_CELL_PX` (`glyph.ts`) — the legibility rule enforced where the caller's own
   * physical size makes it checkable, instead of the caller picking `rings` by eye against
   * a size that might shrink later. Omit it and `rings` is used exactly as given, same as
   * before: with no size, there's nothing to check against.
   */
  diameterPx?: number;
}

export function polarGrid({
  rings,
  sectorsPerUnit = 6,
  densityRamp = 1,
  diameterPx,
}: PolarGridSpec): PolarGrid {
  let ringCount = Math.max(1, Math.floor(rings));
  let legible = true;

  if (diameterPx !== undefined) {
    // The diameter spans `rings * 2` ring-thicknesses (center to edge, twice). Clamping that
    // total and halving it back keeps the ring's own thickness — not the sector arc, which
    // isn't checked here (out of scope: see grid.ts's header and JDB-042's report) — above
    // MIN_CELL_PX.
    const { cells, clamped } = legibleCellCount(diameterPx, ringCount * 2);
    ringCount = Math.floor(cells / 2);
    legible = !clamped;
  }

  return {
    kind: "polar",
    rings: ringCount,
    sectorsPerUnit: Math.max(1, sectorsPerUnit),
    densityRamp: Math.max(0.1, densityRamp),
    legible,
  };
}

/**
 * How many sectors ring `ring` has.
 *
 * `(2 * ring + 1)` is the areal compensation: it's the ratio between ring `ring`'s area and ring
 * 0's, so multiplying the sectors by it leaves the cell the same size across every ring.
 * `densityRamp ** ring` is the aesthetic ramp on top.
 */
export function polarSectors(grid: PolarGrid, ring: number): number {
  const areal = 2 * ring + 1;
  return Math.max(1, Math.round(grid.sectorsPerUnit * areal * grid.densityRamp ** ring));
}

/** Walks the polar grid from inside out. `cy` is the ring, `cx` the sector. */
export function* polarCells(grid: PolarGrid): Generator<Cell> {
  for (let cy = 0; cy < grid.rings; cy += 1) {
    const sectors = polarSectors(grid, cy);
    for (let cx = 0; cx < sectors; cx += 1) {
      yield { cx, cy };
    }
  }
}

/** How many atoms the whole grid has. Used by the emitter to decide whether to switch over. */
export function polarCellCount(grid: PolarGrid): number {
  let total = 0;
  for (let ring = 0; ring < grid.rings; ring += 1) total += polarSectors(grid, ring);
  return total;
}

/* ── The inverse: from a point to its cell ────────────────────────────────────────── */

/*
 * This is what makes interaction possible **without putting a listener on every atom**. A
 * medium-sized chart has thousands of cells; thousands of `onPointerEnter` is what turns a pretty
 * chart into a page that drags. Instead, the emitter puts down **a single capture rectangle** and
 * asks here: point → cell → index → data, in O(1).
 *
 * `u` and `v` are the position inside the box, normalized to `[0, 1]`, with the origin at the top
 * left — which is how they arrive from a `getBoundingClientRect`.
 */

/** Cell under the point, or `null` if it falls outside the grid. */
export function cellAt(grid: CartesianGrid | PolarGrid, u: number, v: number): Cell | null {
  if (u < 0 || u > 1 || v < 0 || v > 1) return null;
  // An empty grid (a legibility or moiré rule clamped it to zero cells) has no cell to return —
  // the alternative, an index clamped to -1, would point at a cell that was never drawn.
  const empty = grid.kind === "cartesian" ? grid.cols <= 0 || grid.rows <= 0 : grid.rings <= 0;
  if (empty) return null;

  if (grid.kind === "cartesian") {
    const cx = Math.min(grid.cols - 1, Math.floor(u * grid.cols));
    const cy = Math.min(grid.rows - 1, Math.floor(v * grid.rows));
    return { cx, cy };
  }

  // Polar: the canvas is a square `rings * 2` cells on a side and its center is the center, so the
  // normalized radius is the distance to the center divided by the half-side. Outside the disk
  // there's no cell, even if the point is still inside the square.
  const dx = u - 0.5;
  const dy = v - 0.5;
  const radius = Math.sqrt(dx * dx + dy * dy) * 2;
  if (radius > 1) return null;

  const ring = Math.min(grid.rings - 1, Math.floor(radius * grid.rings));
  const sectors = polarSectors(grid, ring);
  // `atan2` measures from the +x axis; the grid starts at the top (−90°), like the emitter.
  const turn = (Math.atan2(dy, dx) + Math.PI / 2) / (Math.PI * 2);
  const wrapped = ((turn % 1) + 1) % 1;
  return { cx: Math.min(sectors - 1, Math.floor(wrapped * sectors)), cy: ring };
}

/* ── Moiré-free bounds ─────────────────────────────────────────────────────────────── */

/**
 * Whole cells of `cellPx` that fit along a `layoutPx` axis, and what's left over.
 *
 * `layoutPx / cellPx` almost never comes out whole — a full-bleed container's width is not going
 * to be a multiple of a chosen atom size. Filling the remainder by drawing one wider or narrower
 * cell would make that one cell round to a different device-pixel width than its neighbors once
 * `shapeRendering="crispEdges"` (`DitherSvg`) snaps it, and the seam reads as a moiré against the
 * rest of the grid, not as an off-by-one. So the axis is floored to the last WHOLE cell instead,
 * and the leftover is reported rather than dropped, so whoever lays the chart out can center it
 * (`remainderPx / 2` on each side).
 *
 * A `cellPx` below `MIN_CELL_PX` can't produce a legible cell no matter how it divides, so it
 * settles on the same empty axis (`cells: 0`) a too-small `layoutPx` does — one shape for "too
 * small," whichever rule tripped it (see `glyph.ts`'s `legibleCellCount`, which is the other rule
 * that shape is shared with).
 */
export interface SnappedAxis {
  /** Whole cells that fit. `0` if `cellPx` is illegible or bigger than `layoutPx`. */
  cells: number;
  /** `cells * cellPx` — the exact span the grid occupies. Always `<= layoutPx`. */
  usedPx: number;
  /** `layoutPx − usedPx`, the space left over to center the grid in. */
  remainderPx: number;
}

export function snapToCellSize(layoutPx: number, cellPx: number): SnappedAxis {
  if (cellPx < MIN_CELL_PX || layoutPx < cellPx) {
    return { cells: 0, usedPx: 0, remainderPx: Math.max(0, layoutPx) };
  }
  const cells = Math.floor(layoutPx / cellPx);
  const usedPx = cells * cellPx;
  return { cells, usedPx, remainderPx: layoutPx - usedPx };
}

/**
 * A cartesian grid sized to FIT a layout at a fixed `cellPx`, snapped on both axes so no column
 * or row is a fractional sliver (see `snapToCellSize`). This is the constructor for a chart that
 * cares about its cell's own pixel size — a fixed atom size across a full-bleed container — as
 * opposed to `cartesianGrid(cols, rows)`, which takes the cell count as given and leaves the
 * physical size to whatever CSS scales the SVG to.
 */
export interface SnappedCartesianGrid {
  grid: CartesianGrid;
  remainderWidthPx: number;
  remainderHeightPx: number;
}

export function cartesianGridForLayout(
  widthPx: number,
  heightPx: number,
  cellPx: number,
): SnappedCartesianGrid {
  const width = snapToCellSize(widthPx, cellPx);
  const height = snapToCellSize(heightPx, cellPx);
  return {
    grid: {
      kind: "cartesian",
      cols: width.cells,
      rows: height.cells,
      legible: width.cells > 0 && height.cells > 0,
    },
    remainderWidthPx: width.remainderPx,
    remainderHeightPx: height.remainderPx,
  };
}
