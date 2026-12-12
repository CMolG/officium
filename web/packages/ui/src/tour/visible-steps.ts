import type { TourStep } from "./types";

function isVisible(element: Element): boolean {
  if (element.checkVisibility) return element.checkVisibility({ visibilityProperty: true });
  const view = element.ownerDocument.defaultView;
  for (let node: Element | null = element; node; node = node.parentElement) {
    const style = view?.getComputedStyle(node);
    if (node.hasAttribute("hidden") || style?.display === "none" || style?.visibility === "hidden" || style?.visibility === "collapse") return false;
  }
  return true;
}

/** Phone instructions follow the controls actually shown, even when a layout changes between steps. */
export function visibleTourSteps(steps: readonly TourStep[], phone: boolean, root: ParentNode | null): readonly TourStep[] {
  if (!phone) return steps;
  return steps.filter((step) => !step.hiddenOnPhone && (!step.target || step.when || step.prepare || [...(root?.querySelectorAll(step.target) ?? [])].some(isVisible)));
}
