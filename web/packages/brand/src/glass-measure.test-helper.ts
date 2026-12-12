import { renderToStaticMarkup } from "react-dom/server";
import sharp from "sharp";
import { createElement } from "react";

import { JavadabaLogo } from "./JavadabaLogo";

export type Rgb = readonly [number, number, number];

/** Mean color of a product's glass tile at `px`, over its opaque pixels (the board's own sampling). */
export async function meanTileColor(brand: string, px = 64): Promise<Rgb> {
  const markup = renderToStaticMarkup(createElement(JavadabaLogo, { brand, format: "glass", size: px }));
  const { data } = await sharp(Buffer.from(markup)).resize(px, px).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const sum = [0, 0, 0];
  let n = 0;
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3]! < 250) continue;
    for (let c = 0; c < 3; c++) sum[c]! += data[i + c]!;
    n++;
  }
  return [sum[0]! / n, sum[1]! / n, sum[2]! / n];
}

function toLab([r, g, b]: Rgb): [number, number, number] {
  const lin = (v: number) => {
    const s = v / 255;
    return s <= 0.04045 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  };
  const [R, G, B] = [lin(r), lin(g), lin(b)];
  const X = (0.4124564 * R + 0.3575761 * G + 0.1804375 * B) / 0.95047;
  const Y = 0.2126729 * R + 0.7151522 * G + 0.072175 * B;
  const Z = (0.0193339 * R + 0.119192 * G + 0.9503041 * B) / 1.08883;
  const f = (t: number) => (t > 216 / 24389 ? Math.cbrt(t) : (24389 / 27 * t + 16) / 116);
  return [116 * f(Y) - 16, 500 * (f(X) - f(Y)), 200 * (f(Y) - f(Z))];
}

/** CIELAB distance (CIE76) between two sRGB colors; about 2.3 is a just-noticeable difference. */
export function deltaE(a: Rgb, b: Rgb): number {
  const [l1, a1, b1] = toLab(a);
  const [l2, a2, b2] = toLab(b);
  return Math.hypot(l1 - l2, a1 - a2, b1 - b2);
}
