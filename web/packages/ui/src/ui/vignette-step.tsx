import type { CSSProperties, ReactNode } from "react";

/** One beat of a vignette: `index` is its place in the sequence (0 appears first). */
export function VignetteStep({ index, children, className }: { index: number; children: ReactNode; className?: string }) {
  return (
    <div data-jd-step="" style={{ "--jd-step": index } as CSSProperties} className={className}>
      {children}
    </div>
  );
}
