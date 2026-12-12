/**
 * Geometry of the working snake (JAVA-1118). The border is a `rect` with `pathLength="100"` and
 * the snake advances in whole frames: FRAMES steps per lap (30 fps over a 2.4 s lap), so every
 * piece lands on the same frame and abutting butt-capped segments never open a seam.
 */
export const SNAKE_FRAMES = 72;
export const SNAKE_LAP_SECONDS = 2.4;
export const SNAKE_TAIL_SEGMENTS = 19;
const HEAD_FRAMES = 6;

/** Path units travelled per frame. */
export const SNAKE_STEP = 100 / SNAKE_FRAMES;
export const SNAKE_HEAD_LENGTH = HEAD_FRAMES * SNAKE_STEP;

export type SnakeSegment = { length: number; opacity: number; delaySeconds: number; head: boolean };

const frameSeconds = SNAKE_LAP_SECONDS / SNAKE_FRAMES;
const round = (value: number) => Number(value.toFixed(4));

/** Tail pieces trail the head by whole frames, with a linear opacity ramp from ~0.95 down to ~0.05. */
export const SNAKE_SEGMENTS: readonly SnakeSegment[] = [
  ...Array.from({ length: SNAKE_TAIL_SEGMENTS }, (_, i) => ({
    length: round(SNAKE_STEP),
    opacity: round(0.95 - (0.9 * i) / (SNAKE_TAIL_SEGMENTS - 1)),
    delaySeconds: round(-(SNAKE_FRAMES - HEAD_FRAMES - i) * frameSeconds),
    head: false,
  })),
  { length: round(SNAKE_HEAD_LENGTH), opacity: 1, delaySeconds: 0, head: true },
];
