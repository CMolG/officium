import type { ReactNode } from "react";
import { Image, Text as NativeText, View } from "react-native";

import { cn } from "../lib/cn";
import { inkOn } from "../lib/luminance";
import { initialsOf, type AvatarSize } from "./avatar.shared";

export { initialsOf, type AvatarSize };

/*
 * Avatar on Android: the ink disc with initials, a photo when `src` is given, a rounded square for
 * an agent. The name is the label TalkBack speaks; the initials are hidden from it. `presence`
 * draws the dot, and the sentence beside the avatar says what it means.
 */

const SIZES: Record<AvatarSize, string> = {
  s: "size-7",
  m: "size-10",
  l: "size-14",
};
const TEXT: Record<AvatarSize, string> = { s: "text-[10px]", m: "text-[13px]", l: "text-[17px]" };

export interface AvatarProps {
  name: string;
  size?: AvatarSize;
  src?: string;
  agent?: boolean;
  icon?: ReactNode;
  /** The app's accent for an agent (a hex color); its ink is chosen to read on it. */
  accent?: string;
  presence?: boolean;
  className?: string;
}

export function Avatar({ name, size = "m", src, agent = false, icon, accent, presence = false, className }: AvatarProps) {
  const tinted = Boolean(accent && agent);
  const face = (
    <View
      role="img"
      aria-label={name}
      style={tinted ? { backgroundColor: accent } : undefined}
      className={cn(
        "flex shrink-0 flex-row items-center justify-center overflow-hidden",
        agent ? "rounded-[10px]" : "rounded-full",
        !tinted && "bg-[color:var(--jd-ink)]",
        SIZES[size],
        className,
      )}
    >
      {src ? (
        <Image source={{ uri: src }} accessible={false} className="size-full" resizeMode="cover" />
      ) : icon ? (
        <View aria-hidden className="flex flex-row items-center justify-center">{icon}</View>
      ) : (
        <NativeText
          aria-hidden
          style={tinted && accent ? { color: inkOn(accent) } : undefined}
          className={cn("font-bold", TEXT[size], !tinted && "text-[color:var(--jd-page)]")}
        >
          {initialsOf(name)}
        </NativeText>
      )}
    </View>
  );
  if (!presence) return face;
  return (
    <View className="relative flex shrink-0 flex-row">
      {face}
      <View aria-hidden className="absolute bottom-0 right-0 size-3 rounded-full border-2 border-[color:var(--jd-page)] bg-[color:var(--jd-ok)]" />
    </View>
  );
}
