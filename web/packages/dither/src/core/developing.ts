import { quantizeCell } from "./quantize";

/*
 * developing.ts — a photo's tiny stored dither, stepped up while the real picture loads (JAVA-2418).
 *
 * The server keeps, per photo, under 300 bytes: `[width, height, bits...]`, a 1-bit picture whose long
 * edge is at most 48 dots, base64. This file decodes it and answers, for a stage, which rung every cell
 * of a bigger grid takes: 48 dots, then 96, then 192 dots in four inks. Pure: no DOM, no clock.
 */

/** The stored picture: `bits` hold `width * height` dots, least significant bit first. */
export interface DevelopingDither {
  width: number;
  height: number;
  bits: Uint8Array;
}

/** The long edge, in dots, of each stage, and how many rungs of the ramp (off included) it draws. */
export const DEVELOPING_STAGES = [
  { dots: 48, levels: 2 },
  { dots: 96, levels: 2 },
  { dots: 192, levels: 5 },
] as const;

export type DevelopingStage = 0 | 1 | 2;

/** The stage a person who asked for less motion sees: one still, the middle one. */
export const DEVELOPING_STILL_STAGE: DevelopingStage = 1;

const ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

function base64Bytes(text: string): Uint8Array | null {
  const clean = text.replace(/=+$/, "");
  const out = new Uint8Array(Math.floor((clean.length * 6) / 8));
  let acc = 0;
  let bitCount = 0;
  let at = 0;
  for (const char of clean) {
    const value = ALPHABET.indexOf(char);
    if (value < 0) return null;
    acc = (acc << 6) | value;
    bitCount += 6;
    if (bitCount >= 8) {
      bitCount -= 8;
      out[at++] = (acc >> bitCount) & 0xff;
    }
  }
  return out;
}

/** The payload as the server sends it, or null when it is absent or not a picture. */
export function decodeDither(payload: string | null | undefined): DevelopingDither | null {
  if (!payload) return null;
  const bytes = base64Bytes(payload);
  if (!bytes || bytes.length < 3) return null;
  const width = bytes[0]!;
  const height = bytes[1]!;
  const bits = bytes.subarray(2);
  if (width < 1 || height < 1 || bits.length * 8 < width * height) return null;
  return { width, height, bits };
}

function cellSpan(span: number): number {
  const whole = Math.round(span);
  // Division can put a whole bitmap row one floating-point step above its integer.
  return Math.abs(span - whole) <= Number.EPSILON * span ? whole : span;
}

/** Exact photo frame in cell units. Whole edge cells extend equally beyond its short axis. */
export function developingFrame(
  dither: Pick<DevelopingDither, "width" | "height">,
  stage: DevelopingStage,
  aspectRatio?: number,
): { x: number; y: number; width: number; height: number } {
  const ratio = aspectRatio !== undefined && Number.isFinite(aspectRatio) && aspectRatio > 0
    ? aspectRatio : dither.width / dither.height;
  const dots = DEVELOPING_STAGES[stage].dots;
  const width = cellSpan(ratio >= 1 ? dots : dots * ratio);
  const height = cellSpan(ratio >= 1 ? dots / ratio : dots);
  return { x: (Math.ceil(width) - width) / 2, y: (Math.ceil(height) - height) / 2, width, height };
}

/** Whole cells cover the exact frame; the long axis always has the stage's 48, 96 or 192 cells. */
export function developingGrid(
  dither: Pick<DevelopingDither, "width" | "height">,
  stage: DevelopingStage,
  aspectRatio?: number,
): { cols: number; rows: number } {
  const frame = developingFrame(dither, stage, aspectRatio);
  return { cols: Math.ceil(frame.width), rows: Math.ceil(frame.height) };
}

function dotAt(dither: DevelopingDither, x: number, y: number): number {
  const cx = Math.min(dither.width - 1, Math.max(0, x));
  const cy = Math.min(dither.height - 1, Math.max(0, y));
  const dot = cy * dither.width + cx;
  return (dither.bits[dot >> 3]! >> (dot & 7)) & 1;
}

/** Brightness in [0, 1] at a point of the stored picture, a bilinear blend of its four nearest dots. */
function grayAt(dither: DevelopingDither, u: number, v: number): number {
  const x = u * dither.width - 0.5;
  const y = v * dither.height - 0.5;
  const x0 = Math.floor(x);
  const y0 = Math.floor(y);
  const fx = x - x0;
  const fy = y - y0;
  const top = dotAt(dither, x0, y0) * (1 - fx) + dotAt(dither, x0 + 1, y0) * fx;
  const bottom = dotAt(dither, x0, y0 + 1) * (1 - fx) + dotAt(dither, x0 + 1, y0 + 1) * fx;
  return top * (1 - fy) + bottom * fy;
}

/**
 * The rung of cell `(cx, cy)` at `stage`. The first two stages are on or off (the block); the last
 * quantizes the blended picture with the Bayer matrix into the four inks of the ramp.
 */
export function developingLevel(
  dither: DevelopingDither,
  stage: DevelopingStage,
  cx: number,
  cy: number,
  aspectRatio?: number,
): number {
  const frame = developingFrame(dither, stage, aspectRatio);
  const gray = grayAt(dither, (cx + 0.5 - frame.x) / frame.width, (cy + 0.5 - frame.y) / frame.height);
  const { levels } = DEVELOPING_STAGES[stage];
  return levels === 2 ? Number(gray >= 0.5) : quantizeCell(gray, cx, cy, levels);
}
