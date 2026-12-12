import { useEffect, useState } from "react";
import { Keyboard } from "react-native";

/** The soft keyboard's height while it is open, 0 otherwise: a toast sits above it (JAVA-1900). */
export function useKeyboardHeight(): number {
  const [height, setHeight] = useState(0);
  useEffect(() => {
    const show = Keyboard.addListener("keyboardDidShow", (event) => setHeight(event.endCoordinates.height));
    const hide = Keyboard.addListener("keyboardDidHide", () => setHeight(0));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);
  return height;
}
