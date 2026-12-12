import { useLayoutEffect, type RefObject } from "react";

import { fitSelect, SELECT_GAP, SELECT_INSET } from "./select-fit";
import { SELECT_MAX_HEIGHT } from "./select.shared";

function placePanel(trigger: HTMLElement, panel: HTMLElement, content: HTMLElement, view: Window, container: HTMLElement | null, menuWidth?: number) {
  // Theater's fixed containing block is the scaled frame. The DOM rectangles are in screen pixels,
  // while CSS offsets and the content's layout height are in the frame's own pixels.
  const frame = container?.getBoundingClientRect();
  const scale = frame?.width && container?.offsetWidth ? frame.width / container.offsetWidth : 1;
  const viewport = view.visualViewport;
  const originTop = frame?.top ?? 0;
  const originLeft = frame?.left ?? 0;
  const viewportTop = viewport?.offsetTop ?? 0;
  const viewportLeft = viewport?.offsetLeft ?? 0;
  const visibleTop = Math.max(originTop, viewportTop);
  const visibleLeft = Math.max(originLeft, viewportLeft);
  const visibleBottom = Math.min(frame?.bottom ?? Infinity, viewportTop + (viewport?.height ?? view.innerHeight));
  const visibleRight = Math.min(frame?.right ?? Infinity, viewportLeft + (viewport?.width ?? view.innerWidth));
  const containingBottom = frame?.bottom ?? view.innerHeight;
  const triggerBox = trigger.getBoundingClientRect();
  if (triggerBox.bottom < visibleTop || triggerBox.top >= visibleBottom ||
      triggerBox.right < visibleLeft || triggerBox.left >= visibleRight) return false;

  const left = Math.max(triggerBox.left, visibleLeft);
  const room = Math.max(0, (visibleRight - left) / scale - SELECT_INSET);
  if (!room) return false;

  panel.style.left = `${(left - originLeft) / scale}px`;
  panel.style.minWidth = `${Math.min(room, menuWidth ?? triggerBox.width / scale)}px`;
  panel.style.maxWidth = `${room}px`;

  // Measure the padded content at the final width, independently of the scrollport cap and pop-in transform.
  const contentHeight = Number.parseFloat(view.getComputedStyle(content).height) || content.offsetHeight;
  const { side, maxHeight } = fitSelect(
    (triggerBox.top - visibleTop) / scale,
    (visibleBottom - triggerBox.bottom) / scale,
    contentHeight,
    SELECT_MAX_HEIGHT,
  );
  if (!maxHeight) return false;

  const above = side === "above";
  panel.style.top = above ? "" : `${(triggerBox.bottom - originTop) / scale + SELECT_GAP}px`;
  panel.style.bottom = above ? `${(containingBottom - triggerBox.top) / scale + SELECT_GAP}px` : "";
  panel.style.maxHeight = `${maxHeight}px`;
  panel.style.transformOrigin = above ? "bottom" : "top";
  panel.style.visibility = "visible";
  return true;
}

export function useSelectPlacement(
  open: boolean,
  triggerRef: RefObject<HTMLButtonElement | null>,
  panelRef: RefObject<HTMLDivElement | null>,
  contentRef: RefObject<HTMLDivElement | null>,
  container: HTMLElement | null,
  menuWidth: number | undefined,
  onDismiss: () => void,
) {
  useLayoutEffect(() => {
    const trigger = triggerRef.current;
    const panel = panelRef.current;
    const content = contentRef.current;
    const view = trigger?.ownerDocument.defaultView;
    if (!open || !trigger || !panel || !content || !view) return;

    const dismiss = () => {
      panel.style.visibility = "hidden";
      onDismiss();
    };
    const place = () => {
      if (placePanel(trigger, panel, content, view, container, menuWidth)) return true;
      dismiss();
      return false;
    };
    if (!place()) return;

    let frame: number | undefined;
    const schedule = () => {
      if (frame !== undefined) return;
      frame = view.requestAnimationFrame(() => {
        frame = undefined;
        place();
      });
    };
    const onScroll = (event: Event) => {
      if (event.target !== panel) schedule();
    };
    const observer = view.ResizeObserver ? new view.ResizeObserver(schedule) : undefined;
    observer?.observe(trigger);
    observer?.observe(content);
    if (container) observer?.observe(container);
    // The trigger's scroll ancestors can clip it even while its box is inside the viewport.
    const intersection = view.IntersectionObserver ? new view.IntersectionObserver((entries) => {
      const visible = entries.at(-1)?.intersectionRect;
      if (visible && (!visible.width || !visible.height)) dismiss();
    }) : undefined;
    intersection?.observe(trigger);
    // Capture scroll events from the trigger's scrollable ancestors, including a dialog.
    view.addEventListener("scroll", onScroll, true);
    view.addEventListener("resize", schedule);
    view.visualViewport?.addEventListener("resize", schedule);
    view.visualViewport?.addEventListener("scroll", schedule);
    return () => {
      observer?.disconnect();
      intersection?.disconnect();
      if (frame !== undefined) view.cancelAnimationFrame(frame);
      view.removeEventListener("scroll", onScroll, true);
      view.removeEventListener("resize", schedule);
      view.visualViewport?.removeEventListener("resize", schedule);
      view.visualViewport?.removeEventListener("scroll", schedule);
    };
  }, [open, triggerRef, panelRef, contentRef, container, menuWidth, onDismiss]);
}
