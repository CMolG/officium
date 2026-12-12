import type { CSSProperties } from "react";

import { DEFAULT_RAMP, cellAt, type CartesianGrid, type Cell, type GlyphRamp, type PolarGrid } from "../core";
import {
  ditherPaths,
  gridSize,
  levelPaths,
  type DitherDescription,
  type DitherSource,
} from "./paths";

export * from "./paths";

/*
 * DitherSvg — L4, the emitter. The only layer where the pixel exists.
 *
 * ## How it emits, and why this way
 *
 * **One `<path>` per rung of the ramp, not one node per atom.** A medium-sized chart's grid has
 * thousands of atoms; thousands of `<use>` or `<rect>` elements kill the render and fill the DOM
 * with nodes nobody's going to inspect. By concatenating the subpaths, a whole chart is **at most
 * four nodes**, one per rung, and each one carries its own color: that's what allows a per-atom
 * gradient with no per-atom `fill`.
 *
 * **All coordinates are integers.** The `viewBox` is in cell units (`UNIT = 8` per cell) and the
 * scaling to pixels is done by the SVG, not by arithmetic. It's `grid.ts`'s L0 rule, and it's what
 * makes the piece SSR-able: server rendering and client rendering produce exactly the same string,
 * so there's no hydration mismatch to patch — the problem `DoodleArt.quant` and
 * `FloatingLayer.quant` fix by hand simply cannot happen here.
 *
 * ## Accessibility
 *
 * The visual goes `aria-hidden`. **The semantics live outside**, in the table or text passed in by
 * whoever uses it (`semantics`), because a field of atoms can't be read by a screen reader no
 * matter how many `aria-label`s you put on it. It's not a concession: a chart with no table is a
 * chart half the people out there can't use.
 *
 * ## Interaction: one rectangle, not five thousand listeners
 *
 * `onCellHover` mounts **a single, full-bleed capture `<rect>`** and resolves the point against the
 * grid's inverse (`cellAt`): point → cell → index → data, in O(1). It's `JDB-042`'s block E rule,
 * and it isn't a premature optimization — a `<path>` per rung has no way to receive a
 * `pointerenter` per atom even if it wanted to, so the alternative would have been going back to
 * one node per atom and losing outright what makes this emitter cheap.
 */

export type DitherSvgProps = DitherSource &
  DitherDescription & {
  /** The grid. Cartesian for bars/areas/scatter, polar for radials. */
  grid: CartesianGrid | PolarGrid;
  /**
   * Rungs of the glyph ramp, counting the off state. `2` is binary (block only); `5` uses all four
   * glyphs.
   */
  levels?: number;
  ramp?: GlyphRamp;
  /**
   * Color for each level, from the faintest to the fullest. A single color is used by the whole
   * ramp. It comes in as a parameter: the core doesn't know about `--jd-*` or `accentFor`, and
   * neither does this layer — they're read by whoever mounts it.
   */
  colors?: readonly string[];
  className?: string;
  style?: CSSProperties;
  /** Optional clipped viewport in SVG user units. The grid and its square glyphs keep their scale. */
  viewport?: { x: number; y: number; width: number; height: number };
  /**
   * Called with the cell under the pointer, or with `null` on leave. Mounts the capture rectangle;
   * without this the chart listens for nothing and costs nothing.
   */
  onCellHover?: (cell: Cell | null) => void;
  /**
   * Everything else travels to the `<figure>`: `data-testid`, `data-*`… A chart is a container, and
   * denying it its attributes forces wrapping it in an extra `div`. Same criterion as
   * `@javadaba/ui`'s `Panel`, and for the same lived reason: `data-testid`s are what e2e tests hook
   * into (`StatBlob`'s, for one).
   */
  [prop: `data-${string}`]: unknown;
};

export function DitherSvg({
  grid,
  field,
  levelAt,
  levels = levelAt ? 5 : 2,
  ramp = DEFAULT_RAMP,
  order = 8,
  colors = ["currentColor"],
  className,
  style,
  viewport,
  semantics,
  caption,
  decorative,
  onCellHover,
  ...rest
}: DitherSvgProps) {
  const paths = levelAt
    ? levelPaths(grid, levelAt, levels, ramp)
    : ditherPaths(grid, field, levels, order, ramp);

  const { width, height } = gridSize(grid);

  return (
    <figure className={className} style={style} aria-hidden={decorative ? true : undefined} {...rest}>
      <svg
        aria-hidden="true"
        viewBox={viewport ? `${viewport.x} ${viewport.y} ${viewport.width} ${viewport.height}` : `0 0 ${width} ${height}`}
        width="100%"
        height="100%"
        // Atoms are small, hard shapes: antialiasing blurs them and the ramp stops being
        // distinguishable, which is exactly what the ramp exists to convey.
        shapeRendering="crispEdges"
        style={{ display: "block", overflow: viewport ? "hidden" : "visible" }}
      >
        {paths.map((d, i) =>
          d ? (
            <path
              key={i}
              d={d}
              // `evenodd` is what opens the ring's gap: its two subpaths go in the same `<path>`,
              // and with `nonzero` it would fill in solid.
              fillRule="evenodd"
              fill={colors[Math.min(colors.length - 1, i)]}
            />
          ) : null,
        )}
        {/* GOES LAST ON PURPOSE: in SVG the last element paints on top, and only from there
            does it receive the pointer. Underneath, the `<path>`s would swallow it. */}
        {onCellHover && (
          // Full-bleed and with `fill="none"`: it paints nothing, it only receives. `pointerEvents`
          // explicit because a null fill doesn't capture by default.
          <rect
            x={0}
            y={0}
            width={width}
            height={height}
            fill="none"
            style={{ pointerEvents: "all" }}
            onPointerMove={(event) => {
              const box = event.currentTarget.getBoundingClientRect();
              if (box.width === 0 || box.height === 0) return;
              onCellHover(
                cellAt(
                  grid,
                  (event.clientX - box.left) / box.width,
                  (event.clientY - box.top) / box.height,
                ),
              );
            }}
            onPointerLeave={() => onCellHover(null)}
          />
        )}
      </svg>
      {semantics}
      {caption && <figcaption>{caption}</figcaption>}
    </figure>
  );
}
