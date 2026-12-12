import { useEffect } from "react";
import { AccessibilityInfo, Pressable, Text, View } from "react-native";

import { cn } from "../lib/cn";
import { DEFAULT_UNDO_LABELS, undoSentence, type UndoNoticeLabels } from "./undo-notice.shared";
import type { UndoNoticeController } from "./use-undo-notice";

export type { UndoNoticeLabels };

/*
 * UndoNotice on Android (JAVA-1900): the web's sentence, Undo and Dismiss, in flow, with NO timer
 * (WCAG 2.2.1: the offer stays until it is dismissed, replaced, or the screen is left). Each new
 * sentence is spoken once with `announceForAccessibility`; the view is not a live region, so
 * TalkBack never reads it twice. Both buttons are 44 dp and labelled.
 */

export interface UndoNoticeProps {
  controller: UndoNoticeController;
  /** `raised` is a box with its own surface, for a notice that sits over content. */
  material?: "none" | "raised";
  labels?: Partial<UndoNoticeLabels>;
  className?: string;
}

const BUTTON = "min-h-11 min-w-11 items-center justify-center rounded-[var(--radius-jd-control)] px-3 active:opacity-70";

export function UndoNotice({ controller, material = "none", labels, className }: UndoNoticeProps) {
  const { state, run, clear } = controller;
  const text = { ...DEFAULT_UNDO_LABELS, ...labels };
  const sentence = undoSentence(state);
  const phase = state?.phase;
  const busy = phase === "undoing";

  useEffect(() => {
    if (sentence) AccessibilityInfo.announceForAccessibility(sentence);
  }, [sentence, state?.id]);

  if (!state) return null;
  const action = busy ? text.undoing : phase === "failed" ? text.retry : text.undo;
  return (
    <View
      className={cn(
        "w-full flex-row flex-wrap items-center gap-3",
        material === "raised" && "rounded-[var(--radius-jd-card)] bg-[color:var(--jd-raised)] px-4 py-2",
        className,
      )}
    >
      <Text className="min-w-0 flex-1 basis-48 text-sm text-[color:var(--jd-ink)]">{sentence}</Text>
      {phase !== "undone" && (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={action}
          accessibilityState={{ disabled: busy, busy }}
          onPress={() => !busy && run()}
          className={cn(BUTTON, "border border-[color:var(--jd-control-border)]")}
        >
          <Text className="text-sm font-semibold text-[color:var(--jd-ink)]">{action}</Text>
        </Pressable>
      )}
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={text.dismiss}
        accessibilityState={{ disabled: busy }}
        onPress={() => !busy && clear()}
        className={BUTTON}
      >
        <Text importantForAccessibility="no" className="text-base text-[color:var(--jd-ink)]">✕</Text>
      </Pressable>
    </View>
  );
}
