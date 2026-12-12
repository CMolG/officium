import { useEffect, useMemo, useRef, useSyncExternalStore } from "react";
import { AccessibilityInfo, View } from "react-native";

import { useSystemBars } from "../lib/use-system-bars.native";
import { ToastItem } from "./toast-item.native";
import { useKeyboardHeight } from "./toast-keyboard.native";
import { useAnnouncements } from "./toast-announcements";
import { spokenToast } from "./toast-spoken";
import { toastStore } from "./toast.native";
import { DEFAULT_TOAST_LABELS, type ToastLabels, type ToastViewportProps } from "./toast.shared";

const EMPTY = { visible: [], queued: 0 };
const GAP = 16;

/**
 * The toast stack on Android (JAVA-1900). Mount it once, as a sibling of the app's root screen.
 * It sits above the navigation bar and above the keyboard when it is open, newest nearest the edge.
 * TalkBack hears each toast once, through `announceForAccessibility`; the view is no live region,
 * so nothing is read twice. A finger on the stack holds every clock, as the pointer does on the web.
 */
export function ToastViewport({ labels, onVisibleChange, corner = "bottom" }: ToastViewportProps) {
  const merged = useMemo<ToastLabels>(() => ({ ...DEFAULT_TOAST_LABELS, ...labels }), [labels]);
  const snapshot = useSyncExternalStore(toastStore.subscribe, toastStore.getSnapshot, () => EMPTY);
  const announcements = useAnnouncements(snapshot.visible, merged);
  const bars = useSystemBars();
  const keyboard = useKeyboardHeight();
  const spoken = useRef(new Set<string>());

  useEffect(() => {
    onVisibleChange?.(snapshot.visible.length);
    return () => onVisibleChange?.(0);
  }, [snapshot.visible, onVisibleChange]);

  useEffect(() => {
    for (const announcement of announcements) {
      if (spoken.current.has(announcement.key)) continue;
      spoken.current.add(announcement.key);
      const item = snapshot.visible.find((entry) => `${entry.id}#${entry.revision}` === announcement.key);
      AccessibilityInfo.announceForAccessibility(spokenToast(announcement, item));
    }
  }, [announcements, snapshot.visible]);

  if (snapshot.visible.length === 0) return null;
  const atTop = corner === "top";
  const edge = atTop ? { top: bars.top + GAP } : { bottom: Math.max(bars.bottom, keyboard) + GAP };
  const ordered = atTop ? [...snapshot.visible].reverse() : snapshot.visible;
  return (
    <View
      pointerEvents="box-none"
      accessibilityLabel={merged.stack(snapshot.visible.length + snapshot.queued)}
      onTouchStart={() => toastStore.pause("pointer", true)}
      onTouchEnd={() => toastStore.pause("pointer", false)}
      onTouchCancel={() => toastStore.pause("pointer", false)}
      style={{ position: "absolute", left: 16, right: 16, gap: 8, ...edge }}
    >
      {ordered.map((item) => (
        <ToastItem key={item.id} item={item} labels={merged} onDismiss={toastStore.dismiss} />
      ))}
    </View>
  );
}
