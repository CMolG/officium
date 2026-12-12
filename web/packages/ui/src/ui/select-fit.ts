export const SELECT_GAP = 6;
export const SELECT_INSET = 8;

export function fitSelect(spaceAbove: number, spaceBelow: number, contentHeight: number, heightCap: number) {
  const usableAbove = Math.max(0, spaceAbove - SELECT_GAP - SELECT_INSET);
  const usableBelow = Math.max(0, spaceBelow - SELECT_GAP - SELECT_INSET);
  const above = Math.min(contentHeight, heightCap) > usableBelow && usableAbove > usableBelow;
  return {
    side: above ? "above" : "below",
    maxHeight: Math.min(heightCap, above ? usableAbove : usableBelow),
  } as const;
}
