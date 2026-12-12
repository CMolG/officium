import { Pressable, Text as NativeText, View } from "react-native";
import type { ReactNode } from "react";

import { cn } from "../lib/cn";
import { useControllable } from "../lib/use-controllable";

/*
 * Checkbox on Android: a `Pressable` with the `checkbox` role and `aria-checked` ("mixed" while
 * `indeterminate`), the web's 22 px box with a tick or a dash drawn as text, so the state reads in
 * grayscale. The whole row presses when there is a label. `onChange` receives
 * `{ target: { checked } }` so a web handler moves over. The hit area is at least 44 dp tall.
 */

export interface CheckboxProps {
  checked?: boolean;
  defaultChecked?: boolean;
  onChange?: (event: { target: { checked: boolean } }) => void;
  /** A partly-on "select all": drawn as a dash, announced as mixed. */
  indeterminate?: boolean;
  disabled?: boolean;
  "aria-invalid"?: boolean;
  "aria-label"?: string;
  id?: string;
  className?: string;
  /** The label beside the box. */
  children?: ReactNode;
}

export function Checkbox({
  checked, defaultChecked = false, onChange, indeterminate = false, disabled, className, children, id,
  "aria-invalid": invalid, "aria-label": label,
}: CheckboxProps) {
  const [on, setOn] = useControllable(checked, defaultChecked, (next) => onChange?.({ target: { checked: next } }));
  const filled = on || indeterminate;
  return (
    <Pressable
      role="checkbox"
      aria-checked={indeterminate ? "mixed" : on}
      aria-disabled={disabled || undefined}
      aria-invalid={invalid}
      aria-label={label}
      disabled={disabled}
      nativeID={id}
      onPress={() => setOn(indeterminate ? true : !on)}
      className={cn("flex min-h-11 flex-row items-center gap-3 active:opacity-80", disabled && "opacity-50")}
    >
      <View
        aria-hidden
        className={cn(
          "size-[22px] shrink-0 items-center justify-center rounded-md border",
          filled ? "border-[color:var(--jd-ink)] bg-[color:var(--jd-ink)]" : "border-[color:var(--jd-control-border)] bg-[color:var(--jd-raised)]",
          invalid && "border-2 border-[color:var(--jd-danger)]",
          className,
        )}
      >
        {filled ? (
          <NativeText className="text-sm font-bold leading-none text-[color:var(--jd-page)]">{indeterminate ? "–" : "✓"}</NativeText>
        ) : null}
      </View>
      {children === undefined ? null : <NativeText className="text-sm text-[color:var(--jd-ink)]">{children}</NativeText>}
    </Pressable>
  );
}
