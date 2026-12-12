import type { DevelopingImageProps } from "./developing-image.shared";

/** The SVG placeholder is web-only. Android uses the caller's existing loading state. */
export function DevelopingImage({ fallback = null }: DevelopingImageProps) {
  return fallback;
}

export { DEVELOPING_STEP_MS } from "./developing-image.shared";
