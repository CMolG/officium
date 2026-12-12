import type { ReactNode } from "react";
import { Text as NativeText } from "react-native";

import { cn } from "../lib/cn";

/** FieldHelp on Android: the line under a field that says what it is for, in the faint ink. */
export function FieldHelp({ className, children, id }: { className?: string; children?: ReactNode; id?: string }) {
  return (
    <NativeText nativeID={id} className={cn("text-xs leading-normal text-[color:var(--jd-faint)]", className)}>
      {children}
    </NativeText>
  );
}
