import type { DitherFieldProps } from "./DitherField";

/*
 * Android (ADR 0015): the field is decoration that needs a DOM (a resize observer, the media query
 * for reduced motion, the hidden tab), so the Android half draws nothing until a port card gives
 * it a canvas. JAVA-107 declares that null the static fallback for Sonus's canvas/WebGL backdrops:
 * react-native-svg cannot draw them (JAVA-112), and a native renderer is decided on its own card,
 * measured and behind a port. The web half is `DitherField.tsx`; the pair is held to the same names by
 * `scripts/test/native-subset.test.mjs`.
 */
export function DitherField(props: DitherFieldProps) {
  void props;
  return null;
}
