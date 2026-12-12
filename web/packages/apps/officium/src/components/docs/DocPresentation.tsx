"use client";

import { useMemo } from "react";
import { ChevronLeft, ChevronRight, Maximize2, X } from "lucide-react";
import { markdownSlides, splitFrontmatter } from "@javadaba/rich-text";
import { Dialog, DialogContent, DialogTitle } from "@javadaba/ui";

import { usePresentation } from "../../lib/docs/use-presentation";
import { DocSlideView } from "./DocSlideView";

const BUTTON =
  "flex size-11 shrink-0 flex-row items-center justify-center rounded-[var(--radius-jd-sm)] border border-[color:var(--jd-control-border)] text-[color:var(--jd-ink)] hover:bg-[color:var(--jd-ink)]/[0.06] active:bg-[color:var(--jd-ink)]/[0.12] disabled:opacity-40";

/** The first heading of a slide, which is what a screen reader hears when the slide changes. */
function slideHeading(slide: string): string {
  const match = /^#{1,6}\s+(.+)$/m.exec(slide);
  return match ? match[1].trim() : "Untitled";
}

/**
 * A page presented (JAVA-808): each section of the page, one at a time, over the whole screen. It is a dialog
 * named after the page; Escape or Exit closes it and the focus goes back to what opened it.
 */
export default function DocPresentation({ title, body, opener, onExit }: { title: string; body: string; opener: HTMLElement | null; onExit: () => void }) {
  const slides = useMemo(() => markdownSlides(splitFrontmatter(body).body), [body]);
  const { index, go, fullscreen, toggleFullscreen, fontSize, swipe } = usePresentation(slides.length);
  const last = slides.length - 1;
  return (
    <Dialog open onOpenChange={(open) => !open && onExit()}>
      <DialogContent
        sheetClose={false}
        data-testid="doc-presentation"
        aria-describedby={undefined}
        onOpenAutoFocus={(event) => {
          // Focus rests on the dialog, not on a button: Space then turns the slide instead of pressing Exit.
          event.preventDefault();
          if (event.target instanceof HTMLElement) event.target.focus();
        }}
        onCloseAutoFocus={(event) => {
          // The menu that opened this closed first, so Radix has nothing to return to: the button goes back by hand.
          if (!opener?.isConnected) return;
          event.preventDefault();
          opener.focus();
        }}
        className="inset-0 left-0 top-0 h-full max-h-none w-full max-w-none translate-x-0 translate-y-0 gap-0 overflow-hidden rounded-none p-0 sm:rounded-none max-sm:p-0"
      >
        <DialogTitle className="sr-only">{`Presenting ${title}`}</DialogTitle>
        <p role="status" aria-live="polite" className="sr-only" data-testid="doc-presentation-status">
          {`Slide ${index + 1} of ${slides.length}: ${slideHeading(slides[index] ?? "")}`}
        </p>
        <DocSlideView markdown={slides[index] ?? ""} baseSize={fontSize} swipe={swipe} />
        <div className="flex shrink-0 flex-row items-center justify-between gap-3 border-t border-[color:var(--jd-line)] px-4 py-2">
          <button type="button" className={BUTTON} aria-label="Exit presentation" onClick={onExit}>
            <X size={18} aria-hidden="true" />
          </button>
          <div className="flex flex-row items-center gap-3">
            <button type="button" className={BUTTON} aria-label="Previous slide" disabled={index === 0} onClick={() => go(index - 1)}>
              <ChevronLeft size={18} aria-hidden="true" />
            </button>
            <p className="min-w-16 text-center text-sm tabular-nums text-[color:var(--jd-muted)]" data-testid="doc-presentation-counter">
              {index + 1} / {slides.length}
            </p>
            <button type="button" className={BUTTON} aria-label="Next slide" disabled={index === last} onClick={() => go(index + 1)}>
              <ChevronRight size={18} aria-hidden="true" />
            </button>
          </div>
          <button
            type="button"
            className={BUTTON}
            aria-label={fullscreen === "on" ? "Leave full screen" : "Enter full screen"}
            disabled={fullscreen === "unavailable"}
            onClick={toggleFullscreen}
          >
            <Maximize2 size={14} aria-hidden="true" />
          </button>
        </div>
      </DialogContent>
    </Dialog>
  );
}
