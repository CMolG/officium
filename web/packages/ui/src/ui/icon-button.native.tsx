import type { ReactNode } from "react";
import { Pressable } from "react-native";

import { cn } from "../lib/cn";

/*
 * IconButton on Android: the square that holds one glyph, 44 dp (the touch floor, so `large` is
 * the same size here; the web's 40 px is a declared deviation). `aria-label` is required: TalkBack
 * speaks it. `onClick` is accepted as `onPress`, so a web handler moves over.
 */

export interface IconButtonProps {
  "aria-label": string;
  "aria-pressed"?: boolean;
  large?: boolean;
  disabled?: boolean;
  className?: string;
  children?: ReactNode;
  onClick?: () => void;
}

export function IconButton({
  large: _large, onClick, disabled, className, children, "aria-pressed": pressed, "aria-label": label,
}: IconButtonProps) {
  return (
    <Pressable
      role="button"
      aria-label={label}
      aria-pressed={pressed}
      aria-disabled={disabled || undefined}
      disabled={disabled}
      onPress={onClick}
      className={cn(
        "flex size-11 shrink-0 flex-row items-center justify-center rounded-[var(--radius-jd-control)] active:bg-[color:var(--jd-hover)]",
        disabled && "opacity-50",
        className,
      )}
    >
      {children}
    </Pressable>
  );
}
