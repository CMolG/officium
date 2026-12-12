import type { ReactNode } from "react";
import { Text as NativeText, View } from "react-native";

import { cn } from "../lib/cn";

/** FieldError on Android: the problem and the fix in words, with a "!" in a ring as its shape, announced as an alert. */
export function FieldError({ className, children, id }: { className?: string; children?: ReactNode; id?: string }) {
  return (
    <View role="alert" nativeID={id} className={cn("flex flex-row items-start gap-1.5", className)}>
      <View aria-hidden className="mt-px size-3.5 items-center justify-center rounded-full border border-[color:var(--jd-danger)]">
        <NativeText className="text-[9px] font-bold leading-none text-[color:var(--jd-danger)]">!</NativeText>
      </View>
      <NativeText className="flex-1 text-xs leading-normal text-[color:var(--jd-danger)]">{children}</NativeText>
    </View>
  );
}
