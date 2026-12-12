"use client";

import { useEffect, useLayoutEffect } from "react";
import { createPortal } from "react-dom";
import { focusedElement, portalRoot } from "@javadaba/sdk/platform";

import { focusTourControl, TOUR_FOCUSABLE } from "./focus";
import { nudgeTourCard } from "./nudge";
import { inertOutside, lockScroll } from "./page-inert";
import { endTour, nextTourStep, prevTourStep, refreshTourSteps, tourOpener, useTourStepSequence } from "./store";
import { TourSpotlight } from "./tour-spotlight";
import { TourStepCard } from "./tour-step-card";
import { useTourTarget } from "./use-target";
import { useViewport } from "./use-viewport";
import type { TourDefinition } from "./types";

const DIM = "[data-jd-tour-blocker], [data-jd-tour-scrim]";

/** Whether Enter would already do something where focus is. */
function activates(element: EventTarget | null): boolean {
  return element instanceof Element && element.closest("button, a[href], input, select, textarea") !== null;
}

/**
 * Keyboard (Library 15 § Behavior): Enter or the right arrow for Next, the left arrow for Back, Esc
 * to end, and Tab stays inside the card.
 */
function onKeyDown(event: KeyboardEvent): void {
  if (event.key === "Escape") {
    event.preventDefault();
    event.stopPropagation();
    endTour();
    return;
  }
  const card = document.querySelector<HTMLElement>("[data-jd-tour-card]");
  if (event.key === "ArrowRight" || (event.key === "Enter" && !activates(event.target))) {
    event.preventDefault();
    nextTourStep();
  } else if (event.key === "ArrowLeft") {
    event.preventDefault();
    prevTourStep();
  } else if (event.key === "Tab" && card) {
    const items = [...card.querySelectorAll(TOUR_FOCUSABLE)].filter(
      (item): item is HTMLElement => item instanceof HTMLElement && item.tabIndex >= 0
        && !item.matches(":disabled, [aria-disabled='true']") && !item.closest("[inert], [hidden]")
        && (item.checkVisibility?.({ visibilityProperty: true }) ?? getComputedStyle(item).visibility === "visible"),
    );
    // Safari can omit buttons from sequential navigation even though they accept programmatic focus.
    event.preventDefault();
    event.stopPropagation();
    const current = items.findIndex((item) => item === document.activeElement);
    const next = event.shiftKey ? (current > 0 ? current - 1 : items.length - 1) : (current + 1) % items.length;
    (items[next] ?? card).focus({ preventScroll: true });
  }
}

interface RunningTourProps {
  tour: TourDefinition;
  index: number;
  direction: 1 | -1;
}

/**
 * The tour on screen: the spotlight, the card, the keyboard, and where focus goes back to. A step
 * for a part a phone does not show is skipped on a phone, in the direction the person was going.
 */
export function RunningTour({ tour, index, direction }: RunningTourProps) {
  const viewport = useViewport();
  const step = tour.steps[index];
  const target = useTourTarget(step, `${tour.id}:${index}`);
  const root = portalRoot();
  const ready = target.resolved || !step?.target || Boolean(root?.querySelector(step.target));
  const visibleSteps = useTourStepSequence(tour);
  const visibleIndex = step ? visibleSteps.indexOf(step) : -1;
  const skipped = visibleIndex === -1;

  useLayoutEffect(() => {
    let frame = 0;
    // card://JAVA-2280: responsive mounts can settle after resize without moving the current target.
    const follow = () => {
      refreshTourSteps(tour, ready);
      frame = requestAnimationFrame(follow);
    };
    follow();
    return () => cancelAnimationFrame(frame);
  }, [tour, ready]);

  useLayoutEffect(() => {
    const origin = tourOpener();
    const focused = focusedElement();
    window.addEventListener("keydown", onKeyDown, true);
    return () => {
      window.removeEventListener("keydown", onKeyDown, true);
      // Run after the inert cleanup and skip restoration when another tour replaced this one.
      queueMicrotask(() => {
        if (document.querySelector("[data-jd-tour-card]")) return;
        const fallbacks = tour.returnFocus ? document.querySelectorAll<HTMLElement>(tour.returnFocus) : [];
        focusTourControl(document, [origin, focused, ...fallbacks]);
      });
    };
  }, [tour.returnFocus]);

  useLayoutEffect(() => lockScroll(), []);

  // The page behind is inert; a "Try it" step releases its own target (and the way up to it) alone.
  const targetElement = step?.tryIt && target.element?.isConnected ? target.element : null;
  useLayoutEffect(() => inertOutside(targetElement ? [targetElement] : []), [targetElement, skipped, index]);

  useEffect(() => {
    if (!skipped) return;
    if (direction === -1 && index > 0) prevTourStep();
    else nextTourStep();
  }, [skipped, direction, index]);

  if (!step || skipped) return null;
  // Drawn at the body, so no stacking context of where the product mounts the host (a transformed or
  // z-indexed ancestor) can sink the spotlight under the page it covers.
  return createPortal(
    <div
      data-jd-tour=""
      className="contents"
      onMouseDown={(event) => {
        // The default action would blur the focused control before the click nudges it.
        if (event.target instanceof Element && event.target.matches(DIM)) event.preventDefault();
      }}
      onClick={(event) => {
        if (event.target instanceof Element && event.target.matches(DIM)) nudgeTourCard();
      }}
    >
      <TourSpotlight box={target.box} interactive={Boolean(step.tryIt)} />
      <TourStepCard
        key={index}
        tour={tour}
        step={step}
        index={index}
        visibleIndex={visibleIndex}
        total={visibleSteps.length}
        box={target.box}
        name={target.name}
        viewport={viewport}
      />
    </div>,
    document.body,
  );
}
