import type { ReactNode } from "react";
import { Text as NativeText } from "react-native";

import { cn } from "../lib/cn";

/*
 * InlineLink on Android: a run of text inside a sentence, semi-bold and always underlined, because a
 * link that is only colored fails people who cannot tell the color. It nests inside a Text, so it
 * flows with the words around it. `onClick` is accepted as the press, so a web handler moves over;
 * the screen decides where it goes (the navigation seam), not this piece.
 */

export interface InlineLinkProps {
  onClick?: () => void;
  className?: string;
  children?: ReactNode;
}

export function InlineLink({ onClick, className, children }: InlineLinkProps) {
  return (
    <NativeText
      role="link"
      onPress={onClick}
      className={cn("font-semibold text-[color:var(--jd-ink)] underline", className)}
    >
      {children}
    </NativeText>
  );
}
