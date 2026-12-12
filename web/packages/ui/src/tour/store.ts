"use client";

import { useSyncExternalStore } from "react";
import { portalRoot, viewportSize } from "@javadaba/sdk/platform";

import { PHONE_MAX_WIDTH } from "./placement";
import { visibleTourSteps } from "./visible-steps";
import { canOpenTour } from "./can-open";
import { clearPaused, pauseTourAt, pausedAt } from "./paused";
import { markTourSeen } from "./seen";
import { MAX_TOUR_STEPS, MIN_TOUR_STEPS, type TourDefinition, type TourStep } from "./types";

/*
 * The tour registry and the one running tour. A product registers its tours at module load
 * (`defineTour`) and starts one from anywhere (`startTour`): a menu entry, the window's help
 * button, the first-visit hook. One tour runs at a time; starting another replaces it.
 */

export interface TourState {
  /** The running tour, or null. */
  tourId: string | null;
  /** Zero-based position of the step on screen. */
  index: number;
  /** Which way the person last moved, so a step skipped on a phone is skipped the same way. */
  direction: 1 | -1;
  /** The tour whose closing line is showing. */
  farewellFor: string | null;
}

const IDLE: TourState = { tourId: null, index: 0, direction: 1, farewellFor: null };

const tours = new Map<string, TourDefinition>();
const listeners = new Set<() => void>();
let state: TourState = IDLE;
let sequence: { tour: TourDefinition; steps: readonly TourStep[] } | null = null;

function set(next: TourState): void {
  state = next;
  for (const listen of listeners) listen();
}

/**
 * Registers a tour and returns it. Two to five steps, never more (Curriculum's is two): a longer tour is two tours,
 * one per page, as Tributa does. Registering the same id again replaces it (hot reload).
 */
export function defineTour(definition: TourDefinition): TourDefinition {
  const count = definition.steps.length;
  if (count < MIN_TOUR_STEPS || count > MAX_TOUR_STEPS) {
    throw new Error(`Tour "${definition.id}" has ${count} steps; a tour has ${MIN_TOUR_STEPS} to ${MAX_TOUR_STEPS}.`);
  }
  tours.set(definition.id, definition);
  return definition;
}

export function getTour(tourId: string): TourDefinition | undefined {
  return tours.get(tourId);
}

/** Every registered tour, in registration order. */
export function listTours(): readonly TourDefinition[] {
  return [...tours.values()];
}

/** A tour asked for while a dialog, a form being filled or the release gate was in the way; it opens once. */
let queued: { id: string; opener: HTMLElement | null } | null = null;
let opener: HTMLElement | null = null;

function focusedOpener(active: EventTarget | null = document.activeElement): HTMLElement | null {
  if (!(active instanceof HTMLElement) || active === document.body) return null;
  const popover = active.closest("[data-jd-floating-layer][id]");
  // Replay can be requested while the popover is still mounted. Keep its surviving trigger.
  if (!popover) return active;
  return Array.from(document.querySelectorAll<HTMLElement>("[aria-controls]"))
    .find((trigger) => trigger.getAttribute("aria-controls") === popover.id) ?? active;
}

function open(tourId: string, origin: HTMLElement | null): void {
  queued = null;
  sequence = null;
  opener = origin;
  clearPaused(tourId);
  set({ tourId, index: 0, direction: 1, farewellFor: null });
}

export function tourOpener(): HTMLElement | null {
  return opener;
}

/**
 * Starts a tour from its first step. Returns false when no tour has that id. When the page is not
 * a place a tour may open over (`canOpenTour`), the start waits for the next eligible moment.
 */
export function startTour(tourId: string, source?: EventTarget | null): boolean {
  if (!tours.has(tourId)) return false;
  const doc = typeof document === "undefined" ? null : document;
  const origin = doc ? focusedOpener(source) : null;
  if (doc && !canOpenTour(doc)) {
    queued = { id: tourId, opener: origin };
    return true;
  }
  open(tourId, origin);
  return true;
}

/** Opens the tour asked for while the page was busy, once the page is free. */
export function openQueuedTour(): boolean {
  if (!queued || state.tourId || !canOpenTour(document)) return false;
  open(queued.id, queued.opener);
  return true;
}

/** Whether the step is held back by its `when` (Son-Tour). */
function held(tourId: string, index: number): boolean {
  const when = tours.get(tourId)?.steps[index]?.when;
  if (typeof when === "string") return document.querySelector(when) === null;
  return Boolean(when && !when());
}

/** Stops the running tour at a held step: not recorded as seen, no closing line. */
function pauseRunning(index: number): void {
  if (!state.tourId) return;
  pauseTourAt(state.tourId, index);
  opener = null;
  set(IDLE);
}

/**
 * Picks a stopped tour up from the step it was waiting at, once that step's `when` holds. Returns
 * false while it still does not, or when the tour is not stopped.
 */
export function resumeTour(tourId: string): boolean {
  const index = pausedAt(tourId);
  if (index === undefined || !tours.has(tourId) || held(tourId, index)) return false;
  clearPaused(tourId);
  opener = focusedOpener();
  set({ tourId, index, direction: 1, farewellFor: null });
  return true;
}

/** Ends the running tour for good: it is recorded as seen and the closing line shows. */
export function endTour(): void {
  if (!state.tourId) return;
  markTourSeen(state.tourId);
  clearPaused(state.tourId);
  opener = null;
  set({ ...IDLE, farewellFor: state.tourId });
}

/** One projection supplies progress and navigation while responsive targets settle. */
export function tourStepSequence(tour: TourDefinition): readonly TourStep[] {
  return sequence?.tour === tour ? sequence.steps : tour.steps;
}

export function useTourStepSequence(tour: TourDefinition): readonly TourStep[] {
  return useSyncExternalStore(subscribe, () => tourStepSequence(tour), () => tour.steps);
}

export function refreshTourSteps(tour: TourDefinition, ready = true): readonly TourStep[] {
  if (state.tourId !== tour.id) return tour.steps;
  const phone = ready && (viewportSize()?.w ?? PHONE_MAX_WIDTH) < PHONE_MAX_WIDTH;
  const steps = visibleTourSteps(tour.steps, phone, portalRoot());
  const previous = tourStepSequence(tour);
  if (steps.length !== previous.length || steps.some((step, index) => step !== previous[index])) {
    sequence = { tour, steps };
    set({ ...state });
  }
  return tourStepSequence(tour);
}

function adjacentIndex(tour: TourDefinition, direction: 1 | -1): number | undefined {
  const indices = refreshTourSteps(tour).map((step) => tour.steps.indexOf(step));
  return direction === 1 ? indices.find((index) => index > state.index) : indices.reverse().find((index) => index < state.index);
}

/** Next visible step; on the last one, Done: the tour ends. */
export function nextTourStep(): void {
  const tour = state.tourId ? tours.get(state.tourId) : undefined;
  if (!tour) return;
  const next = adjacentIndex(tour, 1);
  if (next === undefined) {
    endTour();
    return;
  }
  if (held(tour.id, next)) {
    pauseRunning(next);
    return;
  }
  set({ ...state, index: next, direction: 1 });
}

/** Back one step. There is no Back on the first. */
export function prevTourStep(): void {
  const tour = state.tourId ? tours.get(state.tourId) : undefined;
  if (!tour) return;
  const previous = adjacentIndex(tour, -1);
  if (previous !== undefined) set({ ...state, index: previous, direction: -1 });
}

/**
 * The person did what a step asked: moves on. With a `stepId`, only when that step is the one on
 * screen, so a late event from an earlier step cannot skip a later one.
 */
export function advanceTour(stepId?: string): void {
  const tour = state.tourId ? tours.get(state.tourId) : undefined;
  if (!tour) return;
  const current = tour.steps[state.index];
  if (stepId !== undefined && (current?.id ?? String(state.index)) !== stepId) return;
  nextTourStep();
}

/** Hides the closing line. */
export function dismissFarewell(): void {
  if (state.farewellFor) set({ ...state, farewellFor: null });
}

export function tourState(): TourState {
  return state;
}

function subscribe(listen: () => void): () => void {
  listeners.add(listen);
  return () => {
    listeners.delete(listen);
  };
}

/** The running tour and step; the server and the first paint see no tour. */
export function useTourState(): TourState {
  return useSyncExternalStore(subscribe, () => state, () => IDLE);
}

/** Test seam: forget every tour and the running one. */
export function resetTours(): void {
  tours.clear();
  sequence = null;
  queued = null;
  opener = null;
  set(IDLE);
}
