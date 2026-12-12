/** The arithmetic of `Slider` on Android: a touch or a TalkBack step becomes a value on the track. */

export interface SliderRange {
  min: number;
  max: number;
  step: number;
}

/** The value snapped to `step` from `min`, held inside the track. */
export function snapValue(value: number, { min, max, step }: SliderRange): number {
  const snapped = min + Math.round((value - min) / step) * step;
  const decimals = (String(step).split(".")[1] ?? "").length;
  return Math.min(max, Math.max(min, Number(snapped.toFixed(decimals))));
}

/** The value under a touch `x` dp from the track's start, on a track `width` dp wide. */
export function valueAt(x: number, width: number, range: SliderRange): number {
  if (width <= 0) return range.min;
  const fraction = Math.min(1, Math.max(0, x / width));
  return snapValue(range.min + fraction * (range.max - range.min), range);
}

/** How far along the track a value sits, as a percent. */
export function percentOf(value: number, { min, max }: SliderRange): number {
  return max === min ? 0 : ((Math.min(max, Math.max(min, value)) - min) / (max - min)) * 100;
}

/** TalkBack's increment and decrement actions: one step, held inside the track. */
export function stepped(value: number, direction: 1 | -1, range: SliderRange): number {
  return snapValue(value + direction * range.step, range);
}
