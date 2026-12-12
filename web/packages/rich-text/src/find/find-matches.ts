import type { Node as ProseMirrorNode } from "@tiptap/pm/model";

export interface FindOptions {
  query: string;
  caseSensitive: boolean;
  regex: boolean;
}

export interface FindMatch {
  from: number;
  to: number;
}

export interface FindResult {
  matches: FindMatch[];
  /** Set when the regular expression does not compile: nothing matches then. */
  error?: string;
}

const ESCAPE = /[.*+?^${}()|[\]\\]/g;

/** The expression a query stands for, without the global flag (so `String.replace` takes one match). */
export function findExpression(options: FindOptions, global = false): RegExp | null {
  if (!options.query) return null;
  const source = options.regex ? options.query : options.query.replace(ESCAPE, "\\$&");
  const flags = `${global ? "g" : ""}u${options.caseSensitive ? "" : "i"}`;
  try {
    return new RegExp(source, flags);
  } catch {
    return null;
  }
}

/**
 * Every occurrence of the query in the document. Each textblock is searched on its own, its inline
 * text joined through a position map; an inline atom (a mention, an image, a hard break) is a
 * separator, so a match never spans one, nor two blocks. Zero-length matches are skipped.
 */
export function findMatches(doc: ProseMirrorNode, options: FindOptions): FindResult {
  if (!options.query) return { matches: [] };
  const expression = findExpression(options, true);
  if (!expression) return { matches: [], error: "invalid" };
  const matches: FindMatch[] = [];
  doc.descendants((block, blockPos) => {
    if (!block.isTextblock) return true;
    // One text per run of consecutive text nodes: an atom ends the run.
    let run = "";
    let runStart = 0;
    const flush = () => {
      if (run) collect(run, runStart, expression, matches);
      run = "";
    };
    block.forEach((child, offset) => {
      if (child.isText) {
        if (!run) runStart = blockPos + 1 + offset;
        run += child.text ?? "";
      } else flush();
    });
    flush();
    return false;
  });
  return { matches };
}

function collect(text: string, start: number, expression: RegExp, into: FindMatch[]): void {
  expression.lastIndex = 0;
  for (let match = expression.exec(text); match; match = expression.exec(text)) {
    if (match[0].length === 0) {
      expression.lastIndex += 1;
      continue;
    }
    into.push({ from: start + match.index, to: start + match.index + match[0].length });
  }
}

/** The text run (consecutive text nodes of one block) holding a match, and where the match starts in it. */
function runAround(doc: ProseMirrorNode, match: FindMatch): { text: string; offset: number } {
  const $from = doc.resolve(match.from);
  const blockStart = $from.start();
  let run = "";
  let runStart = 0;
  let found: { text: string; offset: number } | null = null;
  const flush = () => {
    if (!found && run && match.from >= runStart && match.from < runStart + run.length) found = { text: run, offset: match.from - runStart };
    run = "";
  };
  $from.parent.forEach((child, offset) => {
    if (child.isText) {
      if (!run) runStart = blockStart + offset;
      run += child.text ?? "";
    } else flush();
  });
  flush();
  return found ?? { text: doc.textBetween(match.from, match.to), offset: 0 };
}

/** What `$$`, `$&`, `` $` ``, `$'`, `$1` and `$<name>` stand for in a replacement, as `String.replace` reads them. */
function expand(result: RegExpExecArray, text: string, template: string): string {
  const before = text.slice(0, result.index);
  const after = text.slice(result.index + result[0].length);
  return template.replace(/\$(\$|&|`|'|\d{1,2}|<[^>]*>)/g, (all, token: string) => {
    if (token === "$") return "$";
    if (token === "&") return result[0];
    if (token === "`") return before;
    if (token === "'") return after;
    if (token.startsWith("<")) return result.groups?.[token.slice(1, -1)] ?? (result.groups ? "" : all);
    const group = Number(token);
    return group >= 1 && group < result.length ? (result[group] ?? "") : all;
  });
}

/**
 * The text that replaces one match. Literal mode inserts the replacement as typed; regex mode reads
 * `$1`-style groups, matching against the whole text run at the match's offset so a lookahead,
 * a lookbehind or an anchor sees the context it depends on.
 */
export function replacementFor(doc: ProseMirrorNode, options: FindOptions, match: FindMatch, template: string): string {
  if (!options.regex) return template;
  const expression = findExpression(options, true);
  if (!expression) return template;
  const { text, offset } = runAround(doc, match);
  expression.lastIndex = offset;
  const result = expression.exec(text);
  return result && result.index === offset ? expand(result, text, template) : template;
}
