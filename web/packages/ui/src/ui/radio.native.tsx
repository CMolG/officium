import { Pressable, Text as NativeText, View } from "react-native";
import type { ReactNode } from "react";

import { cn } from "../lib/cn";
import { useControllable } from "../lib/use-controllable";

/*
 * Radio on Android: a `Pressable` with the `radio` role, the web's 22 px circle with a center dot.
 * Android has no `name` group, so the caller owns the set: each choice gets `checked` and
 * `onChange`, and the group is a view with `role="radiogroup"`. A radio only ever turns on by a
 * press, as in the browser. `description` is the quiet second line.
 */

export interface RadioProps {
  checked?: boolean;
  defaultChecked?: boolean;
  onChange?: (event: { target: { checked: boolean } }) => void;
  disabled?: boolean;
  id?: string;
  className?: string;
  children: ReactNode;
  /** The second line under the label. */
  description?: ReactNode;
}

export function Radio({ checked, defaultChecked = false, onChange, disabled, id, className, children, description }: RadioProps) {
  const [on, setOn] = useControllable(checked, defaultChecked, (next) => onChange?.({ target: { checked: next } }));
  return (
    <Pressable
      role="radio"
      aria-checked={on}
      aria-disabled={disabled || undefined}
      disabled={disabled}
      nativeID={id}
      onPress={() => {
        if (!on) setOn(true);
      }}
      className={cn("flex min-h-11 flex-row items-start gap-3 py-2 active:opacity-80", disabled && "opacity-50")}
    >
      <View
        aria-hidden
        className={cn(
          "mt-px size-[22px] shrink-0 items-center justify-center rounded-full border",
          on ? "border-[color:var(--jd-ink)] bg-[color:var(--jd-ink)]" : "border-[color:var(--jd-control-border)] bg-[color:var(--jd-raised)]",
          className,
        )}
      >
        {on ? <View className="size-2 rounded-full bg-[color:var(--jd-page)]" /> : null}
      </View>
      <View className="flex flex-1 flex-col">
        <NativeText className="text-sm font-medium text-[color:var(--jd-ink)]">{children}</NativeText>
        {description ? <NativeText className="text-xs text-[color:var(--jd-faint)]">{description}</NativeText> : null}
      </View>
    </Pressable>
  );
}
