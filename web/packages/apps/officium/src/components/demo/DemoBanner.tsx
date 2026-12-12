"use client";

import { Button, Text } from "@javadaba/ui";

import { OpenOfficiumCta } from "../shell/OpenOfficiumCta";
import type { ReplayPhase } from "./use-demo-replay";

const REPLAY_LABEL: Record<ReplayPhase, string> = {
  idle: "Replay an agent session",
  playing: "Replaying an agent session...",
  done: "Replay again",
};

/**
 * What the demo is, what it gives and what to do next, in one bar above the board: nothing is
 * saved, the replay shows an agent working a board, and the way in is one click away.
 */
export function DemoBanner({ phase, onReplay }: { phase: ReplayPhase; onReplay: () => void }) {
  return (
    <div className="flex flex-col gap-2 border-b border-[var(--jd-line)] px-4 py-3 sm:flex-row sm:flex-wrap sm:items-center sm:gap-3">
      <Text className="min-w-0 text-sm text-[var(--jd-muted)] sm:flex-1">Demo: nothing is saved. Drag a card or open one.</Text>
      <div className="flex flex-row flex-wrap items-center gap-2">
        <Button type="button" variant="outline" size="sm" disabled={phase === "playing"} onClick={onReplay}>
          {REPLAY_LABEL[phase]}
        </Button>
        <OpenOfficiumCta placement="demo" />
      </div>
    </div>
  );
}
