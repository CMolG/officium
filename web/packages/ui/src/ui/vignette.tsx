"use client";

import { viewportSize } from "@javadaba/sdk/platform";
import { useLayoutEffect, useRef, type ReactNode } from "react";

import { cn } from "../lib/cn";

/*
 * Vignette -- the small picture in a "What it does" card (Web-Product 3.06, JAVA-2404): a numbered stage
 * (01, 02, 03) whose steps appear one after the other, ONCE, when the card comes into view.
 *
 * Like `Reveal`, it is a progressive enhancement: the server renders every step in place, so a crawler,
 * a page without JavaScript and a card on the first screen are never blank or moving. After hydration a
 * vignette that starts below the fold is armed (`data-jd-vignette="armed"`), and the first time it is in
 * view it plays (`"playing"`) and the observer is gone: nothing loops, so nothing grows in memory
 * (JAVA-2294). The move is CSS in `tokens.css` and uses `--jd-motion-shift`, which is 0 under reduced
 * motion, so the same rule is a plain fade there and a still for a person who has the page already.
 * A step is any child marked with `<VignetteStep>`.
 */

export interface VignetteProps {
  /** 1-based position among the cards: shown as "01". */
  number: number;
  /** What the picture shows, for assistive technology. The picture itself is decorative. */
  label: string;
  children: ReactNode;
  className?: string;
}

export function Vignette({ number, label, children, className }: VignetteProps) {
  const ref = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const node = ref.current;
    if (!node || typeof IntersectionObserver === "undefined") return;
    const view = viewportSize();
    if (!view || node.getBoundingClientRect().top < view.h) return;

    node.dataset.jdVignette = "armed";
    const observer = new IntersectionObserver(
      (entries) => {
        if (!entries.some((entry) => entry.isIntersecting || entry.boundingClientRect.top < 0)) return;
        node.dataset.jdVignette = "playing";
        observer.disconnect();
      },
      { rootMargin: "0px 0px -12% 0px" },
    );
    observer.observe(node);
    return () => {
      observer.disconnect();
      delete node.dataset.jdVignette;
    };
  }, []);

  return (
    <div
      ref={ref}
      role="img"
      aria-label={label}
      data-jd-component="Vignette"
      className={cn("flex flex-col gap-2 rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-page)] p-3", className)}
    >
      <span aria-hidden="true" className="font-mono text-[11px] tracking-wider text-[color:var(--jd-muted)]">
        {String(number).padStart(2, "0")}
      </span>
      <div aria-hidden="true" className="flex min-w-0 flex-col gap-1.5">
        {children}
      </div>
    </div>
  );
}
