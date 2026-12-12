import { useState } from "react";
import { Text as NativeText, View } from "react-native";

import { cn } from "../lib/cn";
import type { InputProps } from "./field.shared";
import { IconButton } from "./icon-button.native";
import { Input } from "./input.native";

/*
 * PasswordInput on Android: the masked field with its reveal inside the right edge. The web draws
 * an eye; here the reveal says "Show" or "Hide" in words, which needs no icon set and reads in
 * grayscale. The button names what it will do and reports `aria-pressed`, as on the web.
 */

export interface PasswordInputProps extends Omit<InputProps, "type"> {
  /** The reveal's accessible names. Default English; pass the app's language. */
  labels?: { show: string; hide: string };
}

export function PasswordInput({ className, labels = { show: "Show password", hide: "Hide password" }, ...props }: PasswordInputProps) {
  const [shown, setShown] = useState(false);
  return (
    <View className="relative flex flex-row items-center">
      <Input {...props} type={shown ? "text" : "password"} className={cn("pr-20", className)} />
      <IconButton
        aria-label={shown ? labels.hide : labels.show}
        aria-pressed={shown}
        disabled={props.disabled}
        onClick={() => setShown((value) => !value)}
        className="absolute right-0.5 w-16"
      >
        <NativeText className="text-xs font-semibold text-[color:var(--jd-ink)]">{shown ? "Hide" : "Show"}</NativeText>
      </IconButton>
    </View>
  );
}
