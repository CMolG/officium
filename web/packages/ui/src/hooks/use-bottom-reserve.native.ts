/**
 * `useBottomReserve` on Android: there is no page body a bar pads, and the screen owns its safe
 * area. Not type-checked by `packages/ui`'s `tsc` yet (JAVA-99 brings `react-native`).
 */
export function useBottomReserve(_active: boolean): number {
  return 0;
}

/** The tray's box is a web page's concern: on Android the screen lays both out. */
export function usePublishTrayBox(_node: unknown, _active: boolean, _watch: number): void {}

export function useTrayClearance(_active: boolean): number {
  return 0;
}

/** A bottom dock is a web page's concern: on Android the screen lays it out. */
export function useDockReserve(_node: unknown, _active: boolean): void {}
