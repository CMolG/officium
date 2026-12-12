import { findQuote, type CommentQuote, type QuoteRange } from "@javadaba/rich-text";

const BLOCK = "p, li, h1, h2, h3, h4, h5, h6, td, th, pre, blockquote, div, summary";

interface Segment {
  node: Text;
  from: number;
}

/** Match against rendered Markdown, keeping the DOM offsets across inline formatting. */
export function readableRanges(root: HTMLElement, locate = findQuote) {
  const document = root.ownerDocument;
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
    acceptNode: (node) => (node.parentElement?.closest("[data-anchor-skip]") ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT),
  });
  const segments: Segment[] = [];
  let text = "";
  let block: Element | null = null;
  for (let node = walker.nextNode() as Text | null; node; node = walker.nextNode() as Text | null) {
    const here = node.parentElement?.closest(BLOCK) ?? null;
    if (block !== null && here !== block) text += "\n";
    block = here;
    segments.push({ node, from: text.length });
    text += node.data;
  }

  function toRange({ start, end }: QuoteRange): Range | null {
    const from = segments.findLast((s) => s.from <= start);
    const to = segments.findLast((s) => s.from < end);
    if (!from || !to) return null;
    const range = document.createRange();
    range.setStart(from.node, Math.min(start - from.from, from.node.length));
    range.setEnd(to.node, Math.min(end - to.from, to.node.length));
    return range;
  }

  return (quote: CommentQuote) => {
    const place = locate(text, quote);
    const range = place && toRange(place);
    return place && range ? { start: place.start, range } : null;
  };
}

export function readableBlock(root: HTMLElement, range: Range): HTMLElement {
  const node = range.commonAncestorContainer;
  const element = node.nodeType === Node.ELEMENT_NODE ? node as Element : node.parentElement;
  const block = element?.closest<HTMLElement>(BLOCK);
  return block && root.contains(block) ? block : root;
}
