export const TOUR_FOCUSABLE = "button, a[href], input:not([type='hidden']), select, textarea, [tabindex]";

/** A candidate can still be connected after its control is hidden at a responsive breakpoint. */
export function focusTourControl(doc: Document, candidates: Iterable<HTMLElement | null>, exclude?: HTMLElement): boolean {
  for (const control of candidates) {
    if (!control || control === doc.body || !control.isConnected || exclude?.contains(control)
      || control.closest("[inert], [hidden], [aria-hidden='true']") || control.matches(":disabled, [aria-disabled='true']")) continue;
    control.focus({ preventScroll: true });
    if (doc.activeElement === control) return true;
  }
  return false;
}
