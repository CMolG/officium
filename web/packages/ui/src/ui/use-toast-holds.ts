"use client";

import * as React from "react";
import { isHidden, onVisibilityChange } from "@javadaba/sdk/platform";

import { toastStore } from "./toast";
import type { ToastItem } from "./toast-store";

/**
 * The pointer's hold dies with what was hovered (JAVA-2172): a toast dropped under a resting pointer sends no
 * `pointerleave`, so once the toasts change the hold is released when none is left or the last pointer
 * position is no longer inside the stack.
 */
export interface PointerHold {
  /** The last pointer position seen over the stack. */
  at: React.RefObject<{ x: number; y: number } | null>;
  onReleased: () => void;
}

/**
 * The holds that stop every toast clock at once, kept honest (JAVA-1620):
 *
 * - A hidden tab stops the clocks too: nothing expires for someone who is not looking (WCAG 2.2.1).
 * - Unmounting while a hold is on must not leave the clocks stopped for whatever mounts next.
 * - A toast removed under the focus fires no blur (Chrome sends none for a node it drops), so its focus hold
 *   would outlive it and no toast would expire again. Once a toast leaves, the hold is released when focus is
 *   no longer on the stack (`onReleased` tells the stack, which also drops its "focused" look).
 */
export function useToastHolds(
  root: React.RefObject<HTMLElement | null>,
  visible: ToastItem[],
  onReleased: () => void,
  pointer: PointerHold,
) {
  React.useEffect(() => {
    toastStore.pause("hidden", isHidden());
    const stop = onVisibilityChange((hidden) => toastStore.pause("hidden", hidden));
    return () => {
      stop();
      toastStore.pause("hidden", false);
      toastStore.pause("pointer", false);
      toastStore.pause("focus", false);
    };
  }, []);

  React.useEffect(() => {
    const stack = root.current;
    if (stack?.contains(stack.ownerDocument.activeElement)) return;
    toastStore.pause("focus", false);
    onReleased();
  }, [root, visible, onReleased]);

  const { at, onReleased: releasePointer } = pointer;
  React.useEffect(() => {
    const rect = root.current?.getBoundingClientRect();
    const point = at.current;
    const inside = !!rect && !!point && point.x >= rect.left && point.x <= rect.right && point.y >= rect.top && point.y <= rect.bottom;
    if (visible.length > 0 && inside) return;
    toastStore.pause("pointer", false);
    releasePointer();
  }, [root, visible, at, releasePointer]);
}
