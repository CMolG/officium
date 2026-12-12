/*
 * bayer.ts — the ordered rank. The system's central piece.
 *
 * A Bayer matrix of order N assigns each cell of an N×N block a distinct integer **rank**, from 0
 * to N²−1. That's the only thing it does, and it's what's needed:
 *
 *  - As a **quantizer**, the normalized rank is the cell's threshold: it turns on when coverage
 *    exceeds it. By spreading the thresholds across the whole block, 30% coverage turns on 30% of
 *    the cells *spread out*, not one solid block.
 *  - As an **animation engine**, the same rank gives the order. As coverage grows, atoms light up
 *    **in a fixed order** and none of them flicker: whichever was already lit stays lit. A random
 *    order would produce shimmer.
 *
 * That both things come out of the SAME structure is the thesis phase 1 validates. If a quantizer
 * had to be synchronized with a separate animation engine, the design would be wrong.
 *
 * ## Where it comes from, and why it wasn't written twice
 *
 * This was already in the tree twice, in the two forms actually needed, inside
 * `javadaba-landing/src/components/site/dither-gl.ts`: as recursive `bayer2/bayer4/bayer8` in the
 * shader and as an explicit 4×4 matrix for the CSS fallback
 * (`[0,8,2,10, 12,4,14,6, 3,11,1,9, 15,7,13,5]`). It's the hard part, and it was already written,
 * tested, and in production — and step 2 of the laziness algorithm says it gets reused.
 *
 * It lives here once, and **`dither-gl.ts` consumes it from here**. If two Bayer matrices ever end
 * up in this tree again, something was done wrong.
 *
 * ## Zero dependencies, and deterministic
 *
 * Neither `Math.random()` nor `Date.now()`: with the React Compiler active across the eight
 * projects (ADR 0007), an impure core gets memoized over something that changes on its own.
 * Everything in this file is a pure function of its arguments.
 */

/** Supported orders. More than 8 adds nothing: the eye stops being able to tell the spread apart. */
export type BayerOrder = 2 | 4 | 8;

/**
 * Rank matrix of order `order`, in row order (row-major). The value of cell `(x, y)` is
 * `matrix[y * order + x]`, an integer from 0 to `order² − 1`.
 *
 * It's built by the classic recurrence: each level quadruples the previous block with the offsets
 * `[0, 2, 3, 1]`, which is what spreads the thresholds as far apart from each other as possible.
 */
export function bayerMatrix(order: BayerOrder): readonly number[] {
  let matrix: number[] = [0];
  let size = 1;

  while (size < order) {
    const next = new Array<number>(size * size * 4);
    const doubled = size * 2;
    for (let y = 0; y < size; y += 1) {
      for (let x = 0; x < size; x += 1) {
        const base = matrix[y * size + x]! * 4;
        next[y * doubled + x] = base + 0;
        next[y * doubled + (x + size)] = base + 2;
        next[(y + size) * doubled + x] = base + 3;
        next[(y + size) * doubled + (x + size)] = base + 1;
      }
    }
    matrix = next;
    size = doubled;
  }

  return matrix;
}

/** The three matrices, computed once. They're constants: there's no reason to rebuild them. */
const MATRICES: Record<BayerOrder, readonly number[]> = {
  2: bayerMatrix(2),
  4: bayerMatrix(4),
  8: bayerMatrix(8),
};

/**
 * Rank of cell `(cx, cy)`, from 0 to `order² − 1`. The grid is walked in blocks, so coordinates are
 * taken modulo `order` — and the modulo is the Euclidean one, so that a negative coordinate (a grid
 * centered on 0) doesn't return a negative index.
 */
export function bayerRank(cx: number, cy: number, order: BayerOrder = 8): number {
  const x = ((cx % order) + order) % order;
  const y = ((cy % order) + order) % order;
  return MATRICES[order][y * order + x]!;
}

/**
 * Cell threshold, in `[0, 1)`. It's the normalized rank **centered on its step** (`+0.5`): without
 * that half-step, the rank-0 cell has threshold 0 and turns on with 0 coverage, which is a lit atom
 * on empty data.
 */
export function bayerThreshold(cx: number, cy: number, order: BayerOrder = 8): number {
  return (bayerRank(cx, cy, order) + 0.5) / (order * order);
}
