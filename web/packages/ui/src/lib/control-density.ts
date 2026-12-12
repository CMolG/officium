/**
 * The compact control (32 px): one class for every control that sits in a dense panel, so a row of
 * controls lines up without per-control height overrides.
 *
 * The visible size is 32; on a coarse pointer an `::after` extends the hit area vertically to 44
 * (WCAG 2.5.8), never sideways over a neighbor. Declared L3 deviation (`interface-psychology.md`):
 * on a fine pointer 32 meets the 24 px AA minimum. The offset is 7, not 6: an absolute box is placed
 * from the padding edge, so a bordered control loses 1 px of the extension to its border and uses
 * COMPACT_CONTROL_BORDERED (7) to reach the same 44; an unbordered one (Button) keeps 6.
 */
const BASE =
  "min-h-8 relative pointer-coarse:after:absolute pointer-coarse:after:inset-x-0 pointer-coarse:after:content-[''] ";
export const COMPACT_CONTROL = BASE + "pointer-coarse:after:-inset-y-1.5";
export const COMPACT_CONTROL_BORDERED = BASE + "pointer-coarse:after:-inset-y-[7px]";
