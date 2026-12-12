import type { ReactNode } from "react";
import { Pressable } from "react-native";

import { cn } from "../lib/cn";

/*
 * NavItem on Android: one entry of a side navigation, 44 dp tall (the touch floor). The current page
 * is marked twice, as on the web: a raised pill AND a heavier weight, and TalkBack hears it as
 * selected. `folded` is the icon-only entry, so give it an `aria-label`. Children that are text
 * must sit inside a Text, as everywhere on Android.
 */

export interface NavItemProps {
  current?: boolean;
  folded?: boolean;
  "aria-label"?: string;
  onClick?: () => void;
  className?: string;
  children?: ReactNode;
}

export function NavItem({ current = false, folded = false, onClick, className, children, "aria-label": label }: NavItemProps) {
  return (
    <Pressable
      role="link"
      aria-label={label}
      aria-selected={current}
      onPress={onClick}
      className={cn(
        "flex min-h-11 flex-row items-center gap-3 rounded-[var(--radius-jd-control)] px-3 active:bg-[color:var(--jd-hover)]",
        current && "bg-[color:var(--jd-raised)]",
        folded && "size-11 justify-center px-0",
        className,
      )}
    >
      {children}
    </Pressable>
  );
}
