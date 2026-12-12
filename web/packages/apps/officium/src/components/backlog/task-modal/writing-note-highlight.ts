import { markdownPlainText, markdownQuoteText, quoteOf, type CommentQuote, type QuoteRange } from "@javadaba/rich-text";

import type { WritingNote } from "../../../lib/backlog/writing-notes";
import { readableBlock, readableRanges } from "../../../lib/readable-range";

const HIGHLIGHT_NAME = "jd-writing-note";

interface WritingPassage {
  block: HTMLElement;
  range: Range;
  clear?: () => void;
}

function exactPattern(text: string, flags: string) {
  const literal = text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&").replace(/\s+/g, "\\s+");
  return new RegExp(`(?<![\\p{L}\\p{N}_-])${literal}(?![\\p{L}\\p{N}_-])`, flags);
}

/** The checker reports a line and message. Use the quoted words with their context to locate the passage. */
export function writingNoteQuote(markdown: string, note: WritingNote): CommentQuote | null {
  return writingNoteLocation(markdown, note)?.quote ?? null;
}

const compact = (text: string) => text.replace(/\s+/g, "");

function writingNoteLocation(markdown: string, note: WritingNote) {
  const lines = markdown.split(/\r?\n/);
  const index = note.line - 1;
  if (!lines[index]?.trim()) return null;
  const quoted = note.rule === "writing.W8"
    ? /^"[^"]+" uses "([^"]+)"/.exec(note.message)?.[1]
    : /^"([^"]+)"/.exec(note.message)?.[1];
  const before = markdownPlainText(lines.slice(0, index).join("\n"));
  const remainder = lines.slice(index).join("\n");
  const paragraph = markdownPlainText(remainder.split(/\n\s*\n/, 1)[0]);
  const cited = quoted && markdownQuoteText(note.rule === "writing.W7" ? quoted : quoted.replace(/\.\.\.$/, ""));
  const match = cited ? exactPattern(cited, "iu").exec(paragraph) : null;
  if (quoted && !match) return null;
  const line = paragraph.split("\n", 1)[0].trim();
  const start = match ? match.index : paragraph.indexOf(line);
  const exact = match ? match[0] : line;
  if (!exact) return null;
  const text = `${before}\n${markdownPlainText(remainder)}`;
  const offset = before.length + 1 + start;
  // Splitting inside Markdown structure can change parsing. Never guess a passage in that case.
  if (compact(text) !== compact(markdownPlainText(markdown)) || !text.slice(before.length + 1).startsWith(paragraph)) return null;
  return { quote: quoteOf(text, { start: offset, end: offset + exact.length }), text, offset };
}

function findExactQuote(text: string, quote: CommentQuote, source: string, offset: number): QuoteRange | null {
  // Full rendered text confirms the mapping; local context alone cannot distinguish repeated prose.
  if (compact(text) !== compact(source)) return null;
  const sourceStart = compact(source.slice(0, offset)).length;
  for (const match of text.matchAll(exactPattern(quote.exact, "gu"))) {
    const start = match.index;
    const end = start + match[0].length;
    if (compact(text.slice(0, start)).length === sourceStart) return { start, end };
  }
  return null;
}

export function highlightWritingNote(
  origin: HTMLElement, source: { id: string; markdown: string }, note: WritingNote,
): WritingPassage | undefined {
  const document = origin.ownerDocument;
  const root = document.getElementById(source.id);
  if (!root) return;
  const location = writingNoteLocation(source.markdown, note);
  const range = location && readableRanges(root, (text, quote) => findExactQuote(text, quote, location.text, location.offset))(location.quote)?.range;
  if (!range) return;
  return { block: readableBlock(root, range), range, clear: registerHighlight(range, document) };
}

function registerHighlight(range: Range, document: Document) {
  const view = document.defaultView;
  if (!view?.CSS?.highlights || !view.Highlight) return;
  const registry = view.CSS.highlights;
  const highlight = new view.Highlight(range);
  registry.set(HIGHLIGHT_NAME, highlight);
  return () => {
    if (registry.get(HIGHLIGHT_NAME) === highlight) registry.delete(HIGHLIGHT_NAME);
  };
}

function centerInCard(target: HTMLElement, range?: Range) {
  const scroller = target.closest<HTMLElement>("[data-card-scroll]");
  if (!scroller) {
    target.scrollIntoView?.({ block: "center", behavior: "instant" });
    return;
  }
  // Scrolling every ancestor also scrolls the clipped dialog and takes its header off screen.
  const viewportTop = scroller.getBoundingClientRect().top + scroller.clientTop;
  const block = target.getBoundingClientRect();
  const visible = range && block.height > scroller.clientHeight ? range.getBoundingClientRect() : block;
  scroller.scrollBy({ top: visible.top - viewportTop + (visible.height - scroller.clientHeight) / 2, behavior: "instant" });
}

export function revealWritingPassage(origin: HTMLElement, { block, range, clear }: WritingPassage) {
  const view = block.ownerDocument.defaultView;
  const previousTabIndex = block.getAttribute("tabindex");
  let active = true;

  function release() {
    if (!active) return;
    active = false;
    block.removeEventListener("blur", release);
    view?.removeEventListener("keydown", returnToNote, true);
    block.removeAttribute("data-writing-note-passage");
    if (previousTabIndex === null) block.removeAttribute("tabindex");
    else block.setAttribute("tabindex", previousTabIndex);
    clear?.();
  }

  function returnToNote(event: KeyboardEvent) {
    if (event.key !== "Escape" || event.target !== block || !origin.isConnected) return;
    event.preventDefault();
    event.stopPropagation();
    release();
    origin.focus({ preventScroll: true });
    centerInCard(origin);
  }

  block.setAttribute("tabindex", "-1");
  block.setAttribute("data-writing-note-passage", "");
  block.addEventListener("blur", release);
  // The dialog handles Escape on document capture. Give the focused passage first use of it.
  view?.addEventListener("keydown", returnToNote, true);
  block.focus({ preventScroll: true });
  if (block.ownerDocument.activeElement !== block) {
    release();
    return;
  }
  centerInCard(block, range);
  return release;
}
