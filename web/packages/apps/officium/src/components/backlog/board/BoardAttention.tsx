import type { ReactNode } from "react";

import { ReviewStrip, type ReviewStripProps } from "../ReviewStrip";
import { BoardGate } from "./BoardGate";

/** Laptop notices share a row so a pending review does not take height away from the board's columns.
 *  Below `lg` the row dissolves (`contents`) and the review strip, last in the board's column by `order`, docks
 *  at the screen's bottom: it mounts late, so nothing above it may move (card://JAVA-2957). The Theater shows only
 *  the gate and lane. */
export function BoardAttention({ inTheater, children, ...strip }: ReviewStripProps & { inTheater: boolean; children: ReactNode }) {
  return (
    <>
      <BoardGate projectId={strip.projectId} />
      <div className="flex shrink-0 flex-col max-lg:contents lg:flex-row lg:[&>section]:min-w-0 lg:[&>section]:flex-1">
        {!inTheater && <ReviewStrip {...strip} />}
        {children}
      </div>
    </>
  );
}
