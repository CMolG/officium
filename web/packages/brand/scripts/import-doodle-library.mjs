#!/usr/bin/env node
/*
 * Imports the whole Kobayashi Shin collection (JAVA-2520): every drawing as clean strokes and as a
 * sticker, served from R2 under /apps-static, never committed (~43 MB for 734 drawings).
 *
 *   node packages/brand/scripts/import-doodle-library.mjs "<procesados folder>" [--out <dir>]
 *   node packages/brand/scripts/import-doodle-library.mjs "<procesados folder>" --check
 *
 * The folder is the collection's `procesados/`, already clean: `trazos/webp/<id>.webp` (black ink on
 * transparency) and `stickers/webp/<id>.webp` (an opaque drawing with a die-cut white border), plus
 * its two indices. Kobayashi Shin is where the drawings are made; this step keeps Javadaba in sync:
 *
 *   doodle-library/index.json, index_full.json   the collection's indices, verbatim (committed): every
 *                              drawing's Spanish label, emoji, collection, role, model, prompt...
 *   src/doodles/library.json   the catalog @javadaba/brand/doodles/library reads (committed)
 *   javadaba-api/.../javadaba/ai/atelier/cast.tsv   id, clean hash, collection and type of every
 *                              drawing, for the API's ATELIER image engine (committed, JAVA-2767)
 *   <out>/brand/doodles/ref/<id>.<clean hash>.webp   the clean stroke flattened onto white: the image
 *                                                    engine's reference (a transparent one makes the
 *                                                    model draw a different kid, JAVA-2767)
 *   <out>/brand/doodles/{clean,sticker}/<id>.<hash>.webp   the files, named by their content, so a
 *                              URL never changes what it serves and is cached forever
 *   <out>/sync.sh              loads <out>/brand into R2's public bucket, run on the server
 *
 * `--check` writes nothing: it says what changed in the collection since the last import (drawings
 * added, removed or redrawn, indices edited) and exits 1 when Javadaba is behind.
 */
import { createHash } from "node:crypto";
import { copyFileSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import sharp from "sharp";

const VARIANTS = { clean: "trazos", sticker: "stickers" };
const INDICES = ["index.json", "index_full.json"];
const here = (path) => resolve(fileURLToPath(new URL(path, import.meta.url)));
const CATALOG = here("../src/doodles/library.json");
const INDEX_DIR = here("../doodle-library");
const CAST = here("../../../javadaba-api/platform/platform-ai/src/main/resources/javadaba/ai/atelier/cast.tsv");

const args = process.argv.slice(2);
const check = args.includes("--check");
const outAt = args.indexOf("--out");
const out = resolve(outAt >= 0 ? args.splice(outAt, 2)[1] : join(homedir(), ".cache", "javadaba", "doodle-library"));
const [source] = args.filter((a) => a !== "--check");
if (!source || !INDICES.every((f) => existsSync(join(source, f)))) {
  console.error('usage: import-doodle-library.mjs "<procesados folder>" [--out <dir> | --check]  (the folder holds index.json and index_full.json)');
  process.exit(1);
}

const index = JSON.parse(readFileSync(join(source, "index_full.json"), "utf8"));
const hash = (file) => createHash("sha256").update(readFileSync(file)).digest("hex").slice(0, 10);
const fileOf = (item, library) => join(source, item.files[library].webp.path);

const entries = index.items
  .map((item) => {
    if (!/^[a-z0-9_]+$/.test(item.id)) throw new Error(`unexpected id ${JSON.stringify(item.id)}`);
    const files = Object.fromEntries(
      Object.entries(VARIANTS).map(([variant, library]) => {
        const { width, height } = item.files[library].webp;
        if (!existsSync(fileOf(item, library))) throw new Error(`missing ${fileOf(item, library)}`);
        return [variant, { hash: hash(fileOf(item, library)), width, height }];
      }),
    );
    return {
      id: item.id,
      emoji: item.emoji,
      type: item.type,
      collection: item.collection,
      role: item.role ?? null,
      gesture: item.gesture ?? null,
      framing: item.framing,
      ...files,
    };
  })
  .sort((a, b) => a.id.localeCompare(b.id));
// One entry per line: a re-import's diff shows which drawings changed.
const catalog = `[\n${entries.map((e) => JSON.stringify(e)).join(",\n")}\n]\n`;
// The API's image engine casts a drawing by id and sends its URL as a reference (JAVA-2767): it
// reads this cast, written by the same import so it never names a file R2 does not hold.
const cast = `id\tcleanHash\tcollection\ttype\n${entries.map((e) => [e.id, e.clean.hash, e.collection, e.type].join("\t")).join("\n")}\n`;

if (check) {
  const read = (f) => (existsSync(f) ? readFileSync(f, "utf8") : "");
  const before = new Map((read(CATALOG) ? JSON.parse(read(CATALOG)) : []).map((e) => [e.id, JSON.stringify(e)]));
  const now = new Map(entries.map((e) => [e.id, JSON.stringify(e)]));
  const added = [...now.keys()].filter((id) => !before.has(id));
  const removed = [...before.keys()].filter((id) => !now.has(id));
  const changed = [...now.keys()].filter((id) => before.has(id) && before.get(id) !== now.get(id));
  const indices = INDICES.filter((f) => read(join(INDEX_DIR, f)) !== read(join(source, f)));
  if (read(CAST) !== cast) indices.push("atelier cast.tsv");
  const behind = added.length + removed.length + changed.length + indices.length > 0;
  console.log(behind ? "Javadaba is behind Kobayashi Shin:" : `in sync: ${entries.length} drawings, indices identical`);
  for (const [label, list] of [["added", added], ["removed", removed], ["redrawn or re-described", changed], ["indices edited", indices]]) {
    if (list.length) console.log(`  ${label} (${list.length}): ${list.slice(0, 20).join(", ")}${list.length > 20 ? ", ..." : ""}`);
  }
  process.exit(behind ? 1 : 0);
}

rmSync(join(out, "brand"), { recursive: true, force: true });
for (const variant of [...Object.keys(VARIANTS), "ref"]) mkdirSync(join(out, "brand", "doodles", variant), { recursive: true });
for (const item of index.items) {
  const entry = entries.find((e) => e.id === item.id);
  for (const [variant, library] of Object.entries(VARIANTS)) {
    copyFileSync(fileOf(item, library), join(out, "brand", "doodles", variant, `${item.id}.${entry[variant].hash}.webp`));
  }
  await sharp(fileOf(item, VARIANTS.clean))
    .flatten({ background: "#ffffff" })
    .webp({ lossless: true })
    .toFile(join(out, "brand", "doodles", "ref", `${item.id}.${entry.clean.hash}.webp`));
}
writeFileSync(CATALOG, catalog);
writeFileSync(CAST, cast);
mkdirSync(INDEX_DIR, { recursive: true });
for (const f of INDICES) copyFileSync(join(source, f), join(INDEX_DIR, f));

writeFileSync(
  join(out, "sync.sh"),
  `#!/usr/bin/env bash
# Loads the doodle library into R2's public bucket, the one behind servingfiles.uk (JAVA-2528), where
# /apps-static/brand/doodles/... is served from javadaba/brand/doodles/... . Run on the server, from this
# folder: like upload-assets-r2.sh, it reads the R2 token from /srv/javadaba/.env (IP-restricted to the
# server) and never prints it. Only new files are sent; nothing is deleted.
set -euo pipefail
cd "$(dirname "$0")"
ENV_FILE="\${ENV_FILE:-/srv/javadaba/.env}"
read_var() { grep -E "^$1=" "$ENV_FILE" 2>/dev/null | head -1 | cut -d= -f2- | tr -d '"'"'"'\\r'; }
R2_KEY="$(read_var CLOUDFLARE_R2_ACCESS_KEY_ID)"; R2_SEC="$(read_var CLOUDFLARE_R2_SECRET_ACCESS_KEY)"
R2_EP="$(read_var CLOUDFLARE_R2_ENDPOINT)"; R2_BK="$(read_var CLOUDFLARE_R2_BUCKET)"
R2_PREFIX="$(read_var CLOUDFLARE_R2_PREFIX)"; R2_PREFIX="\${R2_PREFIX:-javadaba}"
for v in R2_KEY R2_SEC R2_EP R2_BK; do [[ -n "\${!v}" ]] || { echo "missing from $ENV_FILE: $v" >&2; exit 1; }; done
docker run --rm -e AWS_ACCESS_KEY_ID="$R2_KEY" -e AWS_SECRET_ACCESS_KEY="$R2_SEC" -e AWS_DEFAULT_REGION=auto \\
  -v "$PWD/brand/doodles:/doodles:ro" amazon/aws-cli:latest \\
  s3 sync /doodles "s3://$R2_BK/$R2_PREFIX/brand/doodles" --endpoint-url "$R2_EP" \\
  --cache-control "public, max-age=31536000, immutable" --content-type image/webp --only-show-errors
echo "done: $(find brand -name '*.webp' | wc -l) files synced to $R2_PREFIX/brand/doodles"
sample="$(cd brand/doodles && find . -name '*.webp' -print -quit | sed 's|^\./||')"
code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 "https://javadaba.com/apps-static/brand/doodles/$sample")"
echo "served at /apps-static/brand/doodles/$sample: $code"
`,
  { mode: 0o755 },
);

const counts = Object.fromEntries(["type", "collection"].map((k) => [k, entries.reduce((m, e) => ({ ...m, [e[k]]: (m[e[k]] ?? 0) + 1 }), {})]));
console.log(`${entries.length} drawings cataloged in ${CATALOG}`);
console.log(`by type ${JSON.stringify(counts.type)}, by collection ${JSON.stringify(counts.collection)}`);
console.log(`${entries.length * 3} files staged in ${join(out, "brand")}; load them with ${join(out, "sync.sh")} on the server`);
