"use client";

import { useEffect, useLayoutEffect, useState, useSyncExternalStore, type RefObject } from "react";

/** Where a `FloatingTray` is drawn: its top edge as a distance from the viewport's bottom, and its sides. */
interface TrayBox {
  top: number;
  left: number;
  right: number;
}

let trayBox: TrayBox | null = null;
const trayListeners = new Set<() => void>();
const subscribeTray = (listener: () => void) => {
  trayListeners.add(listener);
  return () => void trayListeners.delete(listener);
};
function publishTray(next: TrayBox | null) {
  const same = next === trayBox || (next && trayBox && next.top === trayBox.top && next.left === trayBox.left && next.right === trayBox.right);
  if (same) return;
  trayBox = next;
  trayListeners.forEach((listener) => listener());
}

/**
 * A `FloatingTray` publishes the box it is drawn in, so a floating piece in the same corner (the toast stack,
 * JAVA-2172) can stack above it. `watch` re-measures when the tray moves without resizing (the consent lift).
 */
export function usePublishTrayBox(node: RefObject<HTMLElement | null>, active: boolean, watch: number) {
  useLayoutEffect(() => {
    const element = node.current;
    if (!active || !element) return;
    const measure = () => {
      const rect = element.getBoundingClientRect();
      publishTray({ top: Math.round(window.innerHeight - rect.top), left: Math.round(rect.left), right: Math.round(rect.right) });
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(element);
    window.addEventListener("resize", measure);
    // A tray docked inside a scrolling container moves with it (a board shorter than its floor).
    window.addEventListener("scroll", measure, { capture: true, passive: true });
    return () => {
      observer.disconnect();
      window.removeEventListener("resize", measure);
      window.removeEventListener("scroll", measure, { capture: true });
      publishTray(null);
    };
  }, [node, active, watch]);
}

/**
 * The height (px) from the viewport's bottom a piece in the bottom-right corner must clear to sit above a
 * tray that shares its column; 0 when there is no tray or it is in another column (a wide desk).
 */
export function useTrayClearance(active: boolean, width = 384, gutter = 16): number {
  const box = useSyncExternalStore(subscribeTray, () => trayBox, () => null);
  const [viewport, setViewport] = useState(0);
  useEffect(() => {
    const read = () => setViewport(window.innerWidth);
    read();
    window.addEventListener("resize", read);
    return () => window.removeEventListener("resize", read);
  }, []);
  if (!active || !box || !viewport) return 0;
  const left = viewport < 640 ? gutter : viewport - gutter - width;
  return box.right > left && box.left < viewport - gutter ? box.top : 0;
}

/**
 * The height (px) something fixed to the bottom of the page reserves for itself, so a floating
 * piece can dock above it instead of under it. The analytics consent bar (`@javadaba/analytics`'s
 * `ConsentBanner`) publishes its height as `body`'s `padding-bottom` while it is on screen; this
 * reads it and follows it. An interactive phone tour sheet reserves its measured top edge with
 * `--jd-tour-bottom-reserve`; a surface's own bottom dock (Officium's review strip on a phone) publishes
 * `--jd-dock-bottom-reserve` on `body` with its height, which sits above the consent bar's padding and so adds to it. The tour and the
 * rest occupy the same bottom band, so the larger reserve wins.
 * `0` while `active` is false.
 *
 * Web half of a pair: on Android there is no page body to pad (`use-bottom-reserve.native.ts`).
 */
export function useBottomReserve(active: boolean): number {
  const [reserve, setReserve] = useState(0);
  useEffect(() => {
    if (!active) return;
    const read = () => {
      const style = getComputedStyle(document.body);
      const custom = (name: string) => Number.parseFloat(style.getPropertyValue(name)) || 0;
      setReserve(Math.max((Number.parseFloat(style.paddingBottom) || 0) + custom("--jd-dock-bottom-reserve"), custom("--jd-tour-bottom-reserve")));
    };
    read();
    const observer = new MutationObserver(read);
    observer.observe(document.body, { attributes: true, attributeFilter: ["style", "class"] });
    return () => observer.disconnect();
  }, [active]);
  return active ? reserve : 0;
}

/**
 * A surface's own bottom dock (Officium's review strip below `lg`) publishes its height on `body`, so a
 * `FloatingTray` in the same corner rises above it (`useBottomReserve` adds it to the consent bar's padding).
 * Nothing is published while the node is not `position: sticky`, i.e. not docked.
 */
export function useDockReserve(node: RefObject<HTMLElement | null>, active: boolean) {
  useEffect(() => {
    const element = node.current;
    if (!active || !element) return;
    const publish = () => document.body.style.setProperty("--jd-dock-bottom-reserve", getComputedStyle(element).position === "sticky" ? `${element.offsetHeight}px` : "0px");
    publish();
    const observer = new ResizeObserver(publish);
    observer.observe(element);
    window.addEventListener("resize", publish);
    return () => {
      observer.disconnect();
      window.removeEventListener("resize", publish);
      document.body.style.removeProperty("--jd-dock-bottom-reserve");
    };
  }, [node, active]);
}
