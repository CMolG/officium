"use client";

import { useBottomReserve, useTrayClearance } from "../hooks/use-bottom-reserve";
import { useTheaterScene } from "../theater/Theater";

const GAP = 16;

/**
 * Where the toast stack hangs from the bottom (px): 16 px off the edge, above the consent bar, and above a
 * `FloatingTray` that shares its column, so the two never overlap (JAVA-2172). Inside a Theater scene the
 * bar is drawn outside the frame and there is no tray to clear, as for the tray itself.
 */
export function useStackBottom(active: boolean): number {
  const inTheater = useTheaterScene() !== null;
  const live = active && !inTheater;
  const reserve = useBottomReserve(live);
  const tray = useTrayClearance(live);
  return Math.max(GAP + reserve, tray > 0 ? tray + GAP / 2 : 0);
}
