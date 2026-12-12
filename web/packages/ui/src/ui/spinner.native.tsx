import { ActivityIndicator } from "react-native";

import { cn } from "../lib/cn";

/** Spinner on Android: the platform's activity indicator, hidden from TalkBack (the sentence beside it says what is happening). */
export function Spinner({ size = 16, className }: { size?: number; className?: string }) {
  return (
    <ActivityIndicator
      aria-hidden
      size={size > 20 ? "large" : "small"}
      className={cn("shrink-0 text-[color:var(--jd-ink)]", className)}
    />
  );
}
