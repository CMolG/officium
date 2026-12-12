#!/usr/bin/env node
/*
 * Exports the Javadaba kid's drawings into src/doodles/{webp,png} with TRANSPARENCY (wave 7, MIG-A03).
 *
 *   node packages/brand/scripts/export-doodles.mjs "<procesados folder>" [<new master name>...]
 *
 * The folder is the collection's `procesados/` (Kobayashi Shin). Its `trazos/png/<name>.png` is already the
 * ink on transparency (black, alpha = the ink's darkness, anti-aliasing included), so a drawing sits on a
 * photograph, a card or a dark surface exactly as the design shows it; this step only re-encodes it:
 * `webp/<name>.webp` (lossless, original size) and `png/<name>.png` (420 px, palettized, for Satori,
 * which cannot read WebP).
 *
 * `procesados/` holds the whole collection (hundreds of drawings, plus a sticker library this package does
 * not use), so only the drawings already in src/doodles/webp are exported, plus the master names given
 * after the folder: those are how a new drawing comes in (then add it to catalog.ts and images.ts).
 *
 * 25 of the 36 kid drawings are named by the design's own word and not by the master's file name
 * (`greeting.png` is `wave`): RENAMES is the only place that says so, and it runs here, at export, never
 * at runtime. Roles keep their file names.
 *
 * javadaba-api keeps byte-for-byte copies of four of the PNGs (album/mail/kid: okay, point, sleepy,
 * worried; AlbumKidArtTest compares them): copy those again after an export that changed them.
 */
import { mkdir, readdir } from "node:fs/promises";
import { existsSync } from "node:fs";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import sharp from "sharp";

const RENAMES = {
  greeting: "wave", crossed_arms: "confident", ready: "salute", thinking: "think", stunned: "dizzy",
  drinking_coffee: "mug", shy: "eager", surprised: "oh", shush: "shh", amazed: "wow", mindblown: "amazed",
  nervous: "oops", sigh: "phew", confused: "huh", sleeping: "sleepy", angry: "grumpy", crying: "cry",
  happy: "glad", laughing: "laugh", thumbsup: "like", thumbsdown: "dislike", pointing: "point",
  celebrating: "yay", clapping: "clap", drinking_pina_colada: "vacation",
};
const MASTER_OF = Object.fromEntries(Object.entries(RENAMES).map(([master, name]) => [name, master]));
const OUT = resolve(fileURLToPath(new URL("../src/doodles", import.meta.url)));
const PNG_SIDE = 420;

const [source, ...added] = process.argv.slice(2);
if (!source) {
  console.error('usage: export-doodles.mjs "<procesados folder>" [<new master name>...]');
  process.exit(1);
}
const inkDir = join(source, "trazos", "png");
if (!existsSync(inkDir)) {
  console.error(`${inkDir} not found: pass the collection's procesados/ folder`);
  process.exit(1);
}
await mkdir(join(OUT, "webp"), { recursive: true });
await mkdir(join(OUT, "png"), { recursive: true });

const current = (await readdir(join(OUT, "webp"))).filter((f) => f.endsWith(".webp")).map((f) => f.slice(0, -5));
const masters = [...new Set([...current.map((name) => MASTER_OF[name] ?? name), ...added])].sort();
const missing = masters.filter((master) => !existsSync(join(inkDir, `${master}.png`)));
if (missing.length) {
  console.error(`not in ${inkDir}: ${missing.join(", ")}`);
  process.exit(1);
}
for (const master of masters) {
  const name = RENAMES[master] ?? master;
  const ink = sharp(join(inkDir, `${master}.png`)).ensureAlpha();
  await ink.clone().webp({ lossless: true, effort: 6 }).toFile(join(OUT, "webp", `${name}.webp`));
  await ink.clone().resize(PNG_SIDE, PNG_SIDE).png({ palette: true, colours: 48, compressionLevel: 9 }).toFile(join(OUT, "png", `${name}.png`));
}
console.log(`${masters.length} drawings exported to ${OUT}`);
