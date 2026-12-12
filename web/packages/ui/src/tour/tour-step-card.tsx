"use client";

import { useEffect, useLayoutEffect, useRef, useState, type CSSProperties } from "react";

import { cn } from "../lib/cn";
import { PHONE_MAX_WIDTH, placeCard, type Box, type Size } from "./placement";
import { advanceTour, endTour, nextTourStep, prevTourStep } from "./store";
import { TourCard } from "./tour-card";
import type { TourDefinition, TourStep } from "./types";

/** A moment to show the tick before the tour moves on by itself. */
const TRIED_PAUSE_MS = 500;

interface TourStepCardProps {
  tour: TourDefinition;
  step: TourStep;
  index: number;
  visibleIndex: number;
  total: number;
  box: Box | null;
  name: string | null;
  viewport: Size;
}

/** The corner a side placement pins the card to, or the middle when nothing is lit. */
function floatingStyle(placement: ReturnType<typeof placeCard> | null): CSSProperties {
  if (!placement) return { position: "fixed", left: 0, top: 0, visibility: "hidden" };
  if (placement.mode === "side") return { position: "fixed", left: placement.left, top: placement.top };
  return { position: "fixed", left: "50%", top: "50%", transform: "translate(-50%, -50%)" };
}

/**
 * One step's card: measured, placed around the lit part, focused, and listening for the action the
 * step asked for. Keyed by the step, so what it remembers (the action was done) starts over.
 */
export function TourStepCard({ tour, step, index, visibleIndex, total, box, name, viewport }: TourStepCardProps) {
  const ref = useRef<HTMLDivElement>(null);
  const [size, setSize] = useState<Size | null>(null);
  const [tried, setTried] = useState(false);
  const sheet = viewport.width > 0 && viewport.width < PHONE_MAX_WIDTH;
  const last = visibleIndex + 1 >= total;
  const placement = size && viewport.width > 0 ? placeCard({ target: box, card: size, viewport, preferred: step.placement }) : null;
  const visible = sheet || placement !== null;

  useLayoutEffect(() => {
    const card = ref.current;
    if (card) setSize({ width: card.offsetWidth, height: card.offsetHeight });
  }, [step, sheet]);

  // Keep bottom-docked controls above the interactive sheet without moving the sheet itself.
  useLayoutEffect(() => {
    const card = ref.current;
    if (!sheet || !step.tryIt || !card) return;
    const body = document.body;
    const before = body.style.getPropertyValue("--jd-tour-bottom-reserve");
    const measure = () => body.style.setProperty("--jd-tour-bottom-reserve", `${viewport.height - card.getBoundingClientRect().top}px`);
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(card);
    return () => {
      observer.disconnect();
      if (before) body.style.setProperty("--jd-tour-bottom-reserve", before);
      else body.style.removeProperty("--jd-tour-bottom-reserve");
    };
  }, [sheet, step.tryIt, viewport.height]);

  useEffect(() => {
    // Floating cards are hidden until measured, and the browser ignores focus while hidden.
    if (!visible) return;
    const next = ref.current?.querySelector<HTMLElement>("[data-jd-tour-next]");
    if (!next) return;
    let frame = 0;
    const focus = () => {
      if (getComputedStyle(next).visibility === "hidden") {
        frame = requestAnimationFrame(focus);
        return;
      }
      next.focus({ preventScroll: true });
    };
    focus();
    return () => cancelAnimationFrame(frame);
  }, [visible]);

  const actionEvent = step.tryIt?.on?.event;
  const actionScope = step.tryIt?.on?.within ?? step.target;
  useEffect(() => {
    if (!actionEvent) return;
    let pause: ReturnType<typeof setTimeout> | undefined;
    const heard = (event: Event) => {
      const from = event.target instanceof Element ? event.target : null;
      if (actionScope && !from?.closest(actionScope)) return;
      setTried(true);
      clearTimeout(pause);
      pause = setTimeout(() => advanceTour(step.id ?? String(index)), TRIED_PAUSE_MS);
    };
    document.addEventListener(actionEvent, heard, true);
    return () => {
      document.removeEventListener(actionEvent, heard, true);
      clearTimeout(pause);
    };
  }, [actionEvent, actionScope, step.id, index]);

  return (
    <TourCard
      ref={ref}
      tour={tour}
      step={step}
      index={visibleIndex}
      total={total}
      last={last}
      tried={tried}
      highlightedName={name}
      variant={sheet ? "sheet" : "card"}
      onBack={prevTourStep}
      onNext={last ? endTour : nextTourStep}
      onEnd={endTour}
      style={sheet ? undefined : floatingStyle(placement)}
      className={cn("z-[201]", sheet && "fixed inset-x-2 bottom-2")}
    />
  );
}
