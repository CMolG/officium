import { useState } from "react";
import { View, type GestureResponderEvent, type LayoutChangeEvent } from "react-native";

import { cn } from "../lib/cn";
import { useControllable } from "../lib/use-controllable";
import { percentOf, stepped, valueAt } from "./slider.shared";

/*
 * Slider on Android: the web's track, fill and thumb, moved by a touch that starts on the track and
 * drags along it. The props are Radix's, for one thumb: `value` or `defaultValue` as a one-item
 * array, `onValueChange`, `min`, `max`, `step`. TalkBack reads it as an adjustable value and its
 * increment and decrement actions move one step. The touch target is 44 dp tall; the track stays 6.
 */

export interface SliderProps {
  value?: number[];
  defaultValue?: number[];
  onValueChange?: (value: number[]) => void;
  onValueCommit?: (value: number[]) => void;
  min?: number;
  max?: number;
  step?: number;
  disabled?: boolean;
  className?: string;
  "aria-label"?: string;
  "aria-labelledby"?: string;
}

export function Slider({
  value, defaultValue, onValueChange, onValueCommit, min = 0, max = 100, step = 1, disabled, className,
  "aria-label": label, "aria-labelledby": labelledBy,
}: SliderProps) {
  const range = { min, max, step };
  const [current, setCurrent] = useControllable(value?.[0], defaultValue?.[0] ?? min, (next) => onValueChange?.([next]));
  const [width, setWidth] = useState(0);
  const percent = percentOf(current, range);
  const move = (event: GestureResponderEvent) => setCurrent(valueAt(event.nativeEvent.locationX, width, range));
  return (
    <View
      role="slider"
      aria-label={label}
      aria-labelledby={labelledBy}
      aria-disabled={disabled || undefined}
      aria-valuemin={min}
      aria-valuemax={max}
      aria-valuenow={current}
      accessibilityActions={[{ name: "increment" }, { name: "decrement" }]}
      onAccessibilityAction={(event) => {
        if (disabled) return;
        const next = stepped(current, event.nativeEvent.actionName === "increment" ? 1 : -1, range);
        setCurrent(next);
        onValueCommit?.([next]);
      }}
      onLayout={(event: LayoutChangeEvent) => setWidth(event.nativeEvent.layout.width)}
      onStartShouldSetResponder={() => !disabled}
      onMoveShouldSetResponder={() => !disabled}
      onResponderGrant={move}
      onResponderMove={move}
      onResponderRelease={() => onValueCommit?.([current])}
      className={cn("relative flex h-11 w-full flex-row items-center", disabled && "opacity-40", className)}
    >
      <View className="h-1.5 w-full flex-row overflow-hidden rounded-full bg-[color:var(--jd-ink)]/10">
        <View className="h-full bg-[color:var(--jd-ink)]" style={{ width: `${percent}%` }} />
      </View>
      <View
        className="absolute size-5 rounded-full border-2 border-[color:var(--jd-ink)] bg-[color:var(--jd-raised)]"
        style={{ left: `${percent}%`, marginLeft: -10 }}
      />
    </View>
  );
}
