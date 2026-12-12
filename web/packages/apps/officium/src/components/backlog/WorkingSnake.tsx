"use client";

import type { CSSProperties } from "react";
import { SNAKE_SEGMENTS } from "./snake-segments";
import { useSnakePaused } from "./use-snake-paused";

/**
 * The "an agent is actively working on this card" border (officium-api.md §4.1): a segment that
 * runs around the card's edge like the game of snake, so the card itself reads as an
 * indeterminate progress indicator. Drawn as SVG `rect`s with `pathLength="100"`, which is what
 * keeps the speed constant along straight edges AND corners -- a rotating conic gradient would
 * sweep by angle and visibly rush through the short sides.
 *
 * The tail fades as one gradient (JAVA-1118): a round-capped head followed by thin butt-capped
 * pieces that abut exactly, each one frame behind the last, with a stroke-opacity ramp
 * (`snake-segments.ts`). The animation steps at 30 fps and pauses while the snake is off-screen
 * or the tab is hidden. Under reduced motion the segments are hidden and the track turns into a
 * steady solid border: the state is still shown, it just doesn't move
 * (`interface-psychology.md` point 5).
 *
 * The parent must be `position: relative`; the SVG overflows it so the stroke sits ON the card's
 * own 1px border instead of inside the padding.
 */
export function WorkingSnake({ radius = 16 }: { radius?: number }) {
  const { ref, paused } = useSnakePaused<SVGSVGElement>();
  return (
    <svg
      ref={ref}
      aria-hidden="true"
      data-paused={paused ? "" : undefined}
      className="officium-snake pointer-events-none absolute inset-0 size-full overflow-visible"
    >
      <rect className="officium-snake-track" width="100%" height="100%" rx={radius} pathLength={100} />
      {SNAKE_SEGMENTS.map((segment, i) => (
        <rect
          key={i}
          className={segment.head ? "officium-snake-segment officium-snake-head" : "officium-snake-segment officium-snake-tail"}
          width="100%"
          height="100%"
          rx={radius}
          pathLength={100}
          style={
            {
              strokeDasharray: `${segment.length} ${100 - segment.length}`,
              strokeOpacity: segment.opacity,
              animationDelay: `${segment.delaySeconds}s`,
            } as CSSProperties
          }
        />
      ))}
    </svg>
  );
}
