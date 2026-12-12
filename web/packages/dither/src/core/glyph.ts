/*
 * glyph.ts — L3, the atom. The shape a cell takes according to its level.
 *
 * ## Everything integer, and why it matters
 *
 * Each cell measures `UNIT × UNIT` user units in the emitter's space, and every glyph is drawn with
 * **integer** coordinates inside that box, circles included (an arc with an integer radius and an
 * integer chord). `UNIT = 28` is what leaves room for the design's four atoms with no decimals: at
 * the large grid's 14 px step one unit is half a pixel, so the dot is 5 px across, the ring 8 px
 * with a 1 px line, the cross 9 px by 2 px, and the block a square of 9 px.
 *
 * Those are the proportions Sonus's and Aura's boards draw (Son-Theater's field and bars, Au-Signature's
 * atoms: wave 7, MIG-A09), not the first ones of Library 13 (a 4 px dot, a 9 px ring, a 10 px cross, an
 * 11 px block with a rounded corner): measured on the boards' own renders, a dot is about 37% of its
 * cell, a ring 56%, a cross 62% and a block 62%, with square corners.
 *
 * It's the L0 rule taken all the way: if the glyph had decimal coordinates, the emitter would go
 * back to writing `float` into the DOM, and with it the hydration mismatch that the all-integer
 * grid exists to avoid (see `grid.ts`).
 *
 * ## The ramp
 *
 * `● → ○ → + → ■`, from less to more ink: dot, ring, cross, block, "a trace, some, a lot, the peak".
 * It's the scale that makes a collision legible: two points in the same cell climb a rung instead
 * of covering each other (see `scatterField`), and it reads in grayscale because each rung has its
 * own shape as well as its own color.
 *
 * ## Legibility: the minimum is hard
 *
 * Below a certain cell size the glyph stops being distinguishable from its neighbor and the ramp
 * lies: everything looks equally full. The minimum is `MIN_CELL_PX`, and it's enforced at grid
 * CONSTRUCTION (`grid.ts`'s `polarGrid` with `diameterPx`, and `legibleCellCount` below) by
 * shrinking the cell COUNT until each cell is big enough for the whole ramp — not by whoever uses
 * the library eyeballing "is N cells still readable at P pixels" (`AnimatedBars`' old comment did
 * exactly that by hand) and not by degrading the ramp itself, which would need a second mechanism
 * for something the cell count already fixes. Card JDB-042 § E: this is where "5×7 cells per
 * glyph" maps onto an engine whose only glyph today is one ramp symbol per cell — there's no
 * dot-matrix text glyph here, so the legibility unit is the cell itself, in `MIN_CELL_PX`.
 */

/** Side length of a cell in the SVG's user units. Chosen so the four glyphs fit with integer
 *  coordinates. */
export const UNIT = 28;

/**
 * Minimum cell side in CSS pixels for the ramp to be distinguishable.
 *
 * 3 px is where a ring of 9/14 of a cell stops having a visible gap on 1× screens. The emitter never
 * sees pixels, so it doesn't check this: the grid's constructors do (see the header above).
 */
export const MIN_CELL_PX = 3;

/** How many cells fit legibly in a `sizePx` axis, and whether `requested` had to shrink. */
export interface LegibleCellCount {
  /** Cells that fit at `>= MIN_CELL_PX` each. Always `<= requested`, never negative. */
  cells: number;
  /** `true` if `requested` asked for more cells than `sizePx` can render legibly. */
  clamped: boolean;
}

/**
 * The enforcement `MIN_CELL_PX` names: given the physical size a grid will actually render at
 * and the cell count someone wants, returns the largest count that still fits at `>= MIN_CELL_PX`
 * per cell. A caller can't get back more cells than the pixels support — there's no separate step
 * to forget.
 *
 * `sizePx < MIN_CELL_PX` and `requested <= 0` both settle on the same empty axis (`cells: 0`),
 * the same terminal state a too-small layout produces in `grid.ts`'s `snapToCellSize`: one check,
 * one shape, instead of two callers each guessing what "too small" returns.
 */
export function legibleCellCount(sizePx: number, requested: number): LegibleCellCount {
  const maxCells = Math.max(0, Math.floor(sizePx / MIN_CELL_PX));
  const wanted = Math.max(0, Math.floor(requested));
  const cells = Math.min(wanted, maxCells);
  return { cells, clamped: cells < wanted };
}

/** The four rungs. The index IS the level: 0 draws nothing. */
export type GlyphRamp = readonly ("dot" | "ring" | "cross" | "block")[];

export const DEFAULT_RAMP: GlyphRamp = ["dot", "ring", "cross", "block"];

/** A circle of integer radius `r` centered at `(cx, cy)`: two half-turns, so it needs no decimals. */
const circle = (cx: number, cy: number, r: number) => `M${cx - r} ${cy}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0z`;

/**
 * Subpath of a glyph in the cell starting at `(x, y)` (user units). Returns `M/h/v/a/z` commands
 * with **integer offsets**, so all the atoms of a given level can be concatenated into a single
 * `<path>`.
 *
 * One `<path>` per level and not one `<use>` per atom: with 5,000 atoms, 5,000 DOM nodes kill the
 * render, and four nodes don't.
 */
export function glyphSubpath(glyph: GlyphRamp[number], x: number, y: number): string {
  switch (glyph) {
    case "dot":
      return circle(x + 14, y + 14, 5);
    case "ring":
      // Two circles in the same path: the parent `<path>`'s `evenodd` fill is what opens the hole.
      return circle(x + 14, y + 14, 8) + circle(x + 14, y + 14, 6);
    case "cross":
      // Two crossed 18 × 4 bars, drawn as a single Greek-cross outline.
      return `M${x + 12} ${y + 5}h4v7h7v4h-7v7h-4v-7h-7v-4h7z`;
    case "block":
      // 18 × 18, square: the boards draw no corner.
      return `M${x + 5} ${y + 5}h18v18h-18z`;
  }
}
