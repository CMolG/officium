/*
 * ink.ts — a ramp's colors on another ground (Library 13, "On ink").
 *
 * Every rung of the ramp has its own color, and each one has to read against the surface it is
 * drawn on: 3 : 1, the floor for a graphic. A ramp made for paper loses its quiet rungs on the
 * showcase surface (near black), so the same data is drawn with the ramp re-mixed toward white
 * until each rung clears the floor. Pure arithmetic on hex colors; a color that is not a hex
 * (a `color-mix(...)`, a `var(...)`) cannot be measured and is returned as it is.
 */

const HEX = /^#(?:[0-9a-f]{3}|[0-9a-f]{6})$/i;

function channels(hex: string): [number, number, number] {
  const h = hex.slice(1);
  const full = h.length === 3 ? [...h].map((c) => c + c).join("") : h;
  return [0, 2, 4].map((i) => parseInt(full.slice(i, i + 2), 16)) as [number, number, number];
}

function luminance(hex: string): number {
  const [r, g, b] = channels(hex).map((c) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  }) as [number, number, number];
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** WCAG contrast ratio between two hex colors, 1 to 21. */
export function contrast(a: string, b: string): number {
  const [high, low] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (high! + 0.05) / (low! + 0.05);
}

/** `hex` moved toward white by `share` (0 keeps it, 1 is white). */
export function towardWhite(hex: string, share: number): string {
  return `#${channels(hex)
    .map((c) =>
      Math.round(c + (255 - c) * share)
        .toString(16)
        .padStart(2, "0"),
    )
    .join("")}`;
}

/**
 * The ramp on a dark ground (Library 13: "levels re-mix toward white so each still reads 3 : 1"):
 * every hex color is lifted toward white by `lift`, and then by whatever more it takes to reach
 * `floor` against `ground`, so the ramp keeps its order and no rung sinks into the surface.
 */
export function onInkRamp(colors: readonly string[], ground = "#111111", floor = 3, lift = 0.4): string[] {
  return colors.map((color) => {
    if (!HEX.test(color)) return color;
    const lifted = towardWhite(color, lift);
    if (contrast(lifted, ground) >= floor) return lifted;
    let low = lift;
    let high = 1;
    for (let i = 0; i < 10; i += 1) {
      const mid = (low + high) / 2;
      if (contrast(towardWhite(color, mid), ground) >= floor) high = mid;
      else low = mid;
    }
    return towardWhite(color, high);
  });
}
