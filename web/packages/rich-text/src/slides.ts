import type { JSONContent } from "@tiptap/core";

import { isEmptyDocument, parseMarkdown, serializeMarkdown } from "./markdown";

/**
 * A page as slides (JAVA-808): its text split at the top-level H1 and H2 headings, each slide
 * written back as Markdown. The split reads the PARSED document, so a `#` line in a code block or
 * a heading inside a `<details>` can never start a slide, and the frontmatter is never in one.
 * Text before the first heading is the first slide; a page with no text has no slides.
 */
export function markdownSlides(source: string): string[] {
  const doc = parseMarkdown(source);
  if (isEmptyDocument(doc)) return [];
  const groups: JSONContent[][] = [];
  for (const block of doc.content ?? []) {
    const startsSlide = block.type === "heading" && Number(block.attrs?.level ?? 1) <= 2;
    if (startsSlide || groups.length === 0) groups.push([]);
    groups[groups.length - 1].push(block);
  }
  return groups.map((content) => serializeMarkdown({ type: "doc", content })).filter(Boolean);
}
