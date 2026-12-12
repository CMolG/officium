import { Pressable, Text, View } from "react-native";
import Animated, { useReducedMotion } from "react-native-reanimated";

import { layerMotion } from "../motion/presets.native";
import type { ToastItem as Item } from "./toast-store";
import type { ToastLabels } from "./toast.shared";

/** The variant as a mark, so colour is never the only channel (interface-psychology point 4). */
const MARK: Record<Item["variant"], string> = { default: "", success: "✓", error: "✕", info: "i", warning: "!" };

const LINK = "min-h-11 min-w-11 items-center justify-center px-1.5 active:opacity-70";

/** One toast on Android: 44 dp, one line, the ink and the page, as the web draws it (Lib-Overlays § toast.stack). */
export function ToastItem({ item, labels, onDismiss }: { item: Item; labels: ToastLabels; onDismiss: (id: string) => void }) {
  const reduced = useReducedMotion();
  const news = [item.title, item.description].filter(Boolean).join(" ");
  const press = (action: NonNullable<Item["action"]>) => () => {
    action.onClick();
    onDismiss(item.id);
  };
  return (
    <Animated.View
      entering={layerMotion("sheet", "in", reduced, 120)}
      exiting={layerMotion("sheet", "out", reduced, 120)}
      pointerEvents={item.state === "closing" ? "none" : "auto"}
    >
      <View
        accessible
        accessibilityLabel={`${labels.variant[item.variant]}: ${item.app ? `${item.app}. ` : ""}${news}`}
        className="min-h-11 w-full flex-row items-center gap-2.5 rounded-xl bg-[color:var(--jd-ink)] pl-3.5 pr-1"
      >
        {MARK[item.variant] !== "" && (
          <Text importantForAccessibility="no" className="w-4 text-center text-[13px] font-bold text-[color:var(--jd-page)]">
            {MARK[item.variant]}
          </Text>
        )}
        <Text numberOfLines={1} className="min-w-0 flex-1 text-[13px] font-semibold text-[color:var(--jd-page)]">
          {item.app && <Text className="font-bold">{`${item.app} · `}</Text>}
          {news}
        </Text>
        {[item.cancel, item.action].map(
          (action) =>
            action && (
              <Pressable key={action.label} accessibilityRole="button" accessibilityLabel={action.label} onPress={press(action)} className={LINK}>
                <Text className="text-[13px] font-semibold text-[color:var(--jd-page)] underline">{action.label}</Text>
              </Pressable>
            ),
        )}
        <Pressable accessibilityRole="button" accessibilityLabel={labels.dismiss} onPress={() => onDismiss(item.id)} className={LINK}>
          <Text importantForAccessibility="no" className="text-[15px] text-[color:var(--jd-page)]">✕</Text>
        </Pressable>
      </View>
    </Animated.View>
  );
}
