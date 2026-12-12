/*
 * @javadaba/dither/core — the core. Pure, deterministic, and **DOM-free**.
 *
 * It doesn't import anything from the workspace, and that's not a coincidence today: it's the
 * topology invariant "the design system doesn't depend on its consumers"
 * (`python3 .harness/skills/topology/topology.py verify`). Colors come in as a parameter; the
 * `--jd-*` tokens are read by the layers above.
 *
 * It also doesn't use `Math.random()` or `Date.now()`. With the React Compiler active across the
 * eight projects (ADR 0007), an impure core gets memoized over something that changes on its own —
 * and besides, a field that isn't a function of its arguments shimmers between frames.
 */

export { bayerMatrix, bayerRank, bayerThreshold, type BayerOrder } from "./bayer";
export {
  cartesianCells,
  cartesianGrid,
  cartesianGridForLayout,
  cellAt,
  polarCellCount,
  polarCells,
  polarGrid,
  polarSectors,
  snapToCellSize,
  type CartesianGrid,
  type Cell,
  type PolarGrid,
  type PolarGridSpec,
  type SnappedAxis,
  type SnappedCartesianGrid,
} from "./grid";
export { areaField, barsField, radialField, scatterField, type ScalarField } from "./field";
export {
  quantizationError,
  quantizeCell,
  snapAxisMax,
  type AtomLevel,
  type QuantizationError,
} from "./quantize";
export {
  DEFAULT_RAMP,
  MIN_CELL_PX,
  UNIT,
  glyphSubpath,
  legibleCellCount,
  type GlyphRamp,
  type LegibleCellCount,
} from "./glyph";
export {
  DITHER_STEP,
  PEAK,
  PHONE_MAX_WIDTH,
  barLevels,
  ditherStep,
  quartileLevel,
  quartiles,
  type Quartiles,
  type RampLevel,
} from "./levels";
export {
  DEVELOPING_STAGES,
  DEVELOPING_STILL_STAGE,
  decodeDither,
  developingFrame,
  developingGrid,
  developingLevel,
  type DevelopingDither,
  type DevelopingStage,
} from "./developing";
export { contrast, onInkRamp, towardWhite } from "./ink";
export {
  RING_FRAMES,
  RING_LOOP_MS,
  RING_STILL_FRAME,
  ringLevel,
  ringPhase,
  type RingsSpec,
} from "./rings";
