"use client";

import { useEffect, useRef } from "react";
import { theaterTarget, type TheaterCursor } from "@javadaba/ui";

import type { InMemoryBacklogRepository } from "../../lib/backlog/memory-repository";
import { AGENT_STEPS, type ScriptState } from "./agent-steps";
import { useSceneSteps } from "./use-scene-steps";

/**
 * BOARD AUTOPILOT -- ONLY for the product page's Theater scene (`board-scene.tsx`). It is not
 * product logic: `/app` never imports this file.
 *
 * The scene is a two-hander, and each actor plays through the channel it really uses:
 *
 * - **The agent** writes DATA, through the same `BacklogRepository` calls an MCP tool makes --
 *   creates cards, moves one to "doing", reports what it is doing, raises a human card that
 *   blocks it. `Board` reacts through `subscribe()`, exactly as it will to a live SSE event.
 * - **The person** uses the UI, through Theater's ghost cursor (`BOARD_CURSOR`): opens the card
 *   that needs them, changes its status in the modal, then filters the board and switches views.
 *   Those are real clicks on the real controls, so a viewer who pauses can do the same.
 *
 * Both run on the SCENE's clock (`useTheaterScene().getElapsed`), not on timers armed at mount:
 * hovering, tapping or scrolling the Theater away freezes the agent and the cursor together, and
 * they resume in step.
 *
 * One known, accepted limitation: `moveCard` on `BacklogRepository` takes no actor parameter
 * (it always attributes the write to the signed-in person) -- a repository shape owned by the
 * app's live-wiring track (JDB-226), not restructured here. Nothing in the board's UI displays
 * that field, so it is invisible to a viewer.
 */

/**
 * The person's half, played by Theater's ghost cursor. `act: true` is a real click on the real
 * control -- the same button a viewer can press.
 */
export const BOARD_CURSOR: readonly TheaterCursor[] = [
  // The card the agent raised shows up in "Needs you": open it...
  { at: 8800, target: theaterTarget("needs-you-card"), click: true, act: true },
  // ...change its status to Deploy from the modal...
  { at: 10000, target: theaterTarget("card-status"), click: true, act: true },
  { at: 11000, target: '[role="listbox"] [data-value="deploy"]', click: true, act: true },
  // ...and close it: the agent's card is no longer blocked.
  { at: 12000, target: theaterTarget("card-close"), click: true, act: true },
  // Then the board itself: only the agents' work, as a list, and back.
  { at: 16000, target: theaterTarget("filter-executor"), click: true, act: true },
  { at: 16800, target: '[role="listbox"] [data-value="ai"]', click: true, act: true },
  { at: 18200, target: theaterTarget("view-list"), click: true, act: true },
  { at: 19400, target: theaterTarget("filter-priority"), click: true, act: true },
  { at: 20000, target: theaterTarget("filter-priority-high"), click: true, act: true },
  { at: 21000, target: theaterTarget("filter-clear"), click: true, act: true },
  { at: 22800, target: theaterTarget("view-board"), click: true, act: true },
];

/** The scene's length in the Theater: the last step plus a beat to read the end state. */
export const BOARD_SCRIPT_MS = 25_500;

export function useBoardAutopilot(repository: InMemoryBacklogRepository, projectId: string): void {
  const stateRef = useRef<ScriptState>({});

  // A new repository is a new pass of the scene (`board-scene.tsx`): the script starts over. This
  // effect is declared before the shared scheduler, so the reset lands before the first step.
  useEffect(() => {
    stateRef.current = {};
  }, [repository]);

  useSceneSteps(AGENT_STEPS, () => ({ repository, projectId, state: stateRef.current }), repository);
}
