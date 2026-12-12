import type { StyleProp, ViewStyle } from "react-native";
import { View } from "react-native";
import Svg, { Path } from "react-native-svg";

import { DEFAULT_RAMP, type CartesianGrid, type GlyphRamp, type PolarGrid } from "../core";
import { ditherPaths, gridSize, levelPaths, type DitherDescription, type DitherSource } from "./paths";

export * from "./paths";

/*
 * DitherSvg on Android (JAVA-107, ADR 0015): the same atoms as the web half, because both draw the
 * strings `paths.ts` emits, one `<Path>` per rung of the ramp in integer cell units. react-native-svg
 * is the owner's choice for SVG on Android (JAVA-112). What a finger cannot do is left out:
 * `onCellHover` has no touch equivalent, and the drawing stays hidden from TalkBack while
 * `semantics`/`caption` carry the numbers, exactly as on the web.
 */
export type DitherSvgProps = DitherSource &
  DitherDescription & {
    grid: CartesianGrid | PolarGrid;
    levels?: number;
    ramp?: GlyphRamp;
    colors?: readonly string[];
    style?: StyleProp<ViewStyle>;
  };

export function DitherSvg({
  grid,
  field,
  levelAt,
  levels = levelAt ? 5 : 2,
  ramp = DEFAULT_RAMP,
  order = 8,
  colors = ["currentColor"],
  style,
  semantics,
  caption,
  decorative,
}: DitherSvgProps) {
  const paths = levelAt ? levelPaths(grid, levelAt, levels, ramp) : ditherPaths(grid, field, levels, order, ramp);
  const { width, height } = gridSize(grid);

  return (
    <View style={style} accessibilityElementsHidden={decorative ? true : undefined} importantForAccessibility={decorative ? "no-hide-descendants" : "auto"}>
      <Svg
        viewBox={`0 0 ${width} ${height}`}
        width="100%"
        height="100%"
        shapeRendering="crispEdges"
        accessibilityElementsHidden
        importantForAccessibility="no-hide-descendants"
      >
        {paths.map((d, i) =>
          d ? <Path key={i} d={d} fillRule="evenodd" fill={colors[Math.min(colors.length - 1, i)]} /> : null,
        )}
      </Svg>
      {semantics}
      {caption}
    </View>
  );
}
