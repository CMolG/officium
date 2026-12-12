/*
 * @javadaba/dither — a data point turns into atoms ordered on a grid, not into a curve.
 *
 * It's axis 2 of `doc://contracts/art-direction` ("hard, quantized geometry") taken to
 * its conclusion, and the card that commissions it is `JDB-042`.
 *
 * ## One package, not seven
 *
 * The original proposal asked for `@dither/core`, `/paint`, `/render-*`, `/charts`, `/ui`,
 * `/react`, and `/tokens`. Here it's **one** with export subpaths, for three reasons from the tree:
 * the naming convention is `@javadaba/*` and `@cmolg/*`; seven packages means seven `package.json`
 * files in the root lock and seven CVE audits; and the separation that actually matters —a pure,
 * DOM-free, deterministic core— is achieved with a file, not a package.
 *
 *   import { barsField, cartesianGrid } from "@javadaba/dither/core";  // no DOM
 *   import { DitherSvg } from "@javadaba/dither/react";                // the emitter
 *
 * ## What exists today
 *
 * **Phase 1** of `JDB-042`'s roadmap, plus the bit of phase 2 that needs its first consumer: grid
 * (cartesian and polar), scalar field, Bayer's ordered rank extracted from `dither-gl.ts`,
 * quantizer with its error exposed, glyph ramp, and SVG emitter. The canvas/WebGL emitter, sectors,
 * and UI pieces are later phases.
 *
 * The first consumer is Aura's `StatBlob`, and it's not decoration: rule 6 of the admission test
 * says a piece with no consumer isn't part of the system, it's a proposal.
 */

export * from "./core";
export * from "./react";
