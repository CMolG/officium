import type { ReactNode } from "react";

export interface DevelopingImageProps {
  dither: string | null | undefined;
  aspectRatio?: number;
  className?: string;
  /** What to show when the dither is missing, invalid, or unsupported. */
  fallback?: ReactNode;
}

/** Where each stage of `DevelopingImage` begins, in ms after the box mounts: 48 dots at once, 96 next, 192 in four inks last. */
export const DEVELOPING_STEP_MS = [0, 350, 900] as const;
