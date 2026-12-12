import type { ReactNode } from "react";
import { Text as NativeText } from "react-native";

import { cn } from "../lib/cn";

/** NavGroupLabel on Android: the small capitals that name a group of `NavItem`s, read as a heading. */
export function NavGroupLabel({ className, children }: { className?: string; children?: ReactNode }) {
  return (
    <NativeText
      role="heading"
      className={cn(
        "px-3 pb-1.5 pt-3.5 text-[10px] font-bold uppercase tracking-[1.4px] text-[color:var(--jd-faint)]",
        className,
      )}
    >
      {children}
    </NativeText>
  );
}
