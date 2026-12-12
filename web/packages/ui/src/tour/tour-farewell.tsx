"use client";

import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { onViewportResize } from "@javadaba/sdk/platform";

import { cn } from "../lib/cn";
import { focusTourControl, TOUR_FOCUSABLE } from "./focus";
import type { TourLabels } from "./types";

/** How long the closing line stays before it leaves by itself. */
const FAREWELL_MS = 9000;
/** Room for the design system's two-pixel outline and its two-pixel offset. */
const FOCUS_CLEARANCE = 4;

function liftAbove(notice: HTMLElement, focus: Element | null, avoid: HTMLElement | null): number {
  const { left, right, height } = notice.getBoundingClientRect();
  const inset = Number.parseFloat(getComputedStyle(notice).bottom) || 0;
  const bottom = notice.ownerDocument.documentElement.clientHeight - inset;
  const obstacles = [
    { rect: focus?.getBoundingClientRect(), gap: FOCUS_CLEARANCE },
    { rect: avoid?.getBoundingClientRect(), gap: inset },
  ].flatMap(({ rect, gap }) => rect && rect.width && rect.height && rect.right + gap > left && rect.left - gap < right
    ? [{ top: rect.top - gap, bottom: rect.bottom + gap }]
    : []);
  let clearBottom = bottom;
  for (const obstacle of obstacles.sort((a, b) => b.bottom - a.bottom)) {
    if (clearBottom > obstacle.top && clearBottom - height < obstacle.bottom) clearBottom = obstacle.top;
  }
  return Math.min(bottom - clearBottom, Math.max(0, bottom - inset - height));
}

/**
 * The line that closes a tour: where to find it again, with a way to close it. A status, not an
 * alert: it does not take focus and leaves by itself.
 */
export function TourFarewell({
  labels,
  lang,
  onClose,
  inline = false,
  avoid,
  returnFocus,
}: {
  labels: TourLabels;
  lang?: string;
  onClose: () => void;
  /** Drawn in the flow (the gallery) instead of docked to the screen. */
  inline?: boolean;
  /** A notification that shares the viewport with this farewell. Pass null while it is absent. */
  avoid?: HTMLElement | null;
  returnFocus?: string;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const launcher = useRef<HTMLElement | null>(null);
  const previous = useRef<HTMLElement | null>(null);
  const [dockAtTop, setDockAtTop] = useState(false);
  const [lift, setLift] = useState(0);

  useLayoutEffect(() => {
    const notice = ref.current;
    // The running tour restores its launcher in a microtask after removing inert.
    queueMicrotask(() => {
      const focused = notice?.ownerDocument.activeElement;
      if (notice?.isConnected && focused instanceof HTMLElement && !notice.contains(focused)) launcher.current = focused;
    });
  }, []);

  useLayoutEffect(() => {
    if (inline) return;
    const notice = ref.current;
    if (!notice) return;
    const doc = notice.ownerDocument;
    let active = true;
    if (avoid) setLift(liftAbove(notice, null, avoid));
    // RunningTour restores focus in a microtask after it removes inert.
    const measure = () => {
      if (!active || !notice.isConnected) return;
      const focused = doc.activeElement;
      const opener = focused === doc.body || notice.contains(focused) ? null : focused;
      if (avoid !== undefined) {
        setLift(liftAbove(notice, opener, avoid));
        return;
      }
      if (!opener) return;
      const focus = opener.getBoundingClientRect();
      const dock = notice.getBoundingClientRect();
      setDockAtTop(
        focus.right + FOCUS_CLEARANCE > dock.left && focus.left - FOCUS_CLEARANCE < dock.right
        && focus.bottom + FOCUS_CLEARANCE > dock.top && focus.top - FOCUS_CLEARANCE < dock.bottom,
      );
    };
    queueMicrotask(measure);
    const observer = avoid === undefined || typeof ResizeObserver === "undefined" ? null : new ResizeObserver(measure);
    if (observer) observer.observe(notice);
    if (avoid) observer?.observe(avoid);
    const unsubscribe = avoid === undefined ? undefined : onViewportResize(measure);
    return () => {
      active = false;
      observer?.disconnect();
      unsubscribe?.();
    };
  }, [inline, avoid]);

  const dismiss = useCallback(() => {
    const notice = ref.current;
    const doc = notice?.ownerDocument;
    if (doc && notice.contains(doc.activeElement)) {
      const fallbacks = returnFocus ? doc.querySelectorAll<HTMLElement>(returnFocus) : [];
      if (!focusTourControl(doc, [launcher.current, ...fallbacks, previous.current], notice)) {
        const reachable = [...doc.querySelectorAll<HTMLElement>(TOUR_FOCUSABLE)].filter((control) => control.tabIndex >= 0);
        focusTourControl(doc, reachable, notice);
      }
    }
    onClose();
  }, [onClose, returnFocus]);

  useEffect(() => {
    const timer = setTimeout(dismiss, FAREWELL_MS);
    return () => clearTimeout(timer);
  }, [dismiss]);

  return (
    <div
      ref={ref}
      role="status"
      lang={lang}
      data-jd-component="TourFarewell"
      style={lift ? { marginBottom: lift } : undefined}
      className={cn(
        "flex w-fit max-w-[calc(100vw-2rem)] flex-row items-center gap-3 rounded-[14px] bg-[color:var(--jd-ink)] px-3.5 py-3 text-[13px] text-[color:var(--jd-page)] shadow-[var(--jd-shadow-overlay)]",
        inline ? "relative" : "fixed inset-x-4 z-[210] mx-auto animate-jd-fade-in motion-reduce:animate-none",
        !inline && (dockAtTop ? "top-4" : "bottom-4"),
      )}
    >
      <span className="min-w-0">{labels.farewell}</span>
      <button
        type="button"
        onFocus={(event) => {
          previous.current = event.relatedTarget instanceof HTMLElement ? event.relatedTarget : null;
        }}
        onClick={dismiss}
        className="min-h-11 min-w-11 shrink-0 cursor-pointer rounded-md bg-transparent px-1 text-[13px] font-semibold text-inherit underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[color:var(--jd-page)]"
      >
        {labels.closeFarewell}
      </button>
    </div>
  );
}
