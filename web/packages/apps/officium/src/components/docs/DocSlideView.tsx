"use client";

import { MarkdownView } from "@javadaba/rich-text";

import { useFitSlide } from "../../lib/docs/use-fit-slide";

/**
 * One slide (JAVA-808), drawn by the page's own renderer without heading ids. It is its own component so the fit
 * runs when the slide is in the document: the dialog's content mounts after the presentation does.
 */
export function DocSlideView({
  markdown,
  baseSize,
  swipe,
}: {
  markdown: string;
  baseSize: number;
  swipe: { onPointerDown: (event: { clientX: number }) => void; onPointerUp: (event: { clientX: number }) => void };
}) {
  const fit = useFitSlide(baseSize, markdown);
  return (
    <div ref={fit.box} onLoadCapture={fit.refit} className="relative flex min-h-0 flex-1 flex-col overflow-y-auto px-6 py-8 md:px-16" {...swipe}>
      <div ref={fit.slide} className="m-auto flex w-full max-w-5xl flex-col" data-testid="doc-slide">
        <MarkdownView markdown={markdown} className="leading-relaxed text-[color:var(--jd-ink)]/90" />
      </div>
    </div>
  );
}
