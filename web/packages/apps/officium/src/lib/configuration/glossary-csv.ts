import type { TermDraft } from "./glossary";

/** One CSV record's fields; a double-quoted field may hold commas and `""` for a quote. */
function fields(line: string): string[] {
  const out: string[] = [];
  let cell = "";
  let quoted = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (quoted && c === '"' && line[i + 1] === '"') {
      cell += '"';
      i++;
    } else if (c === '"') quoted = !quoted;
    else if (c === "," && !quoted) {
      out.push(cell);
      cell = "";
    } else cell += c;
  }
  return [...out, cell].map((f) => f.trim());
}

/**
 * Terms from CSV text: `canonical,synonyms,note,kind,category`, synonyms split by `|`. A header row is skipped and a row
 * with no term is ignored; `expectedVersion` is null, the caller merges with what it already holds.
 */
export function parseGlossaryCsv(text: string): TermDraft[] {
  return text
    .split(/\r?\n/)
    .map((line) => fields(line))
    .filter(([canonical], i) => canonical && !(i === 0 && canonical.toLowerCase() === "canonical"))
    .map(([canonical, synonyms = "", note = "", kind = "", category = ""]) => ({
      canonical,
      synonyms: synonyms.split("|").map((s) => s.trim()).filter(Boolean),
      note: note || null,
      kind: kind || null,
      category: category || null,
      expectedVersion: null,
    }));
}
