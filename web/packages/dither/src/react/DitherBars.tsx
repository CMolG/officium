import type { CSSProperties } from "react";

import { barLevels, cartesianGrid } from "../core";
import { DitherSvg, type DitherDescription } from "./DitherSvg";

/*
 * DitherBars — a bar chart drawn as atoms, the way Sonus draws "Listening this week" (Library 13):
 * each bar a column of glyphs whose rung is its height against the quartiles of all the bars, the
 * top atom one rung louder, one color per rung. It always carries its sentence: pass `caption`
 * (a figcaption with the real numbers), `semantics`, or say it is `decorative`.
 */
export type DitherBarsProps = DitherDescription & {
  /** One value in [0, 1] per bar. */
  values: readonly number[];
  /** Height in cells. */
  rows?: number;
  /** Columns each bar is wide: the design's week is 7 bars of 8. */
  perValue?: number;
  /** One color per rung, from a trace to the peak. */
  colors?: readonly string[];
  className?: string;
  style?: CSSProperties;
};

export function DitherBars({ values, rows = 12, perValue = 1, colors, className, style, ...description }: DitherBarsProps) {
  const columns = values.flatMap((value) => Array.from({ length: Math.max(1, perValue) }, () => value));
  const grid = cartesianGrid(Math.max(1, columns.length), rows);
  return (
    <DitherSvg
      grid={grid}
      levelAt={barLevels(columns, grid)}
      levels={5}
      colors={colors}
      className={className}
      style={style}
      {...description}
    />
  );
}
