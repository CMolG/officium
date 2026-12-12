"use client";

import { useState } from "react";

import { Text } from "@javadaba/ui";

import { capacityHours, fit, fitSentence, forecastDate, type Throughput } from "../../lib/backlog/forecast";
import type { BoardCard } from "../../lib/backlog/board-copy";
import type { Sprint } from "../../lib/backlog/types";

/**
 * A sprint's forecast line (card://JAVA-2399): when it would be done at the project's own pace, what it holds, and what
 * fits. It is a forecast, labeled so, never a deadline on a card. With too little history it prints nothing.
 */
export function SprintForecast({ sprint, cards, rate }: { sprint: Sprint; cards: readonly BoardCard[]; rate: Throughput | null }) {
  const [why, setWhy] = useState(false);
  if (!rate) return null;
  const remaining = cards.reduce((sum, c) => sum + c.estimate, 0);
  const capacity = capacityHours(sprint, rate);
  const day = forecastDate(remaining, rate, new Date()).toLocaleDateString("en-US", { month: "short", day: "numeric" });
  return (
    <div className="flex flex-col gap-1 text-xs text-[color:var(--jd-muted)]">
      <div className="flex flex-row flex-wrap items-center gap-x-3 gap-y-1">
        {remaining > 0 && <Text>Forecast: done around {day}</Text>}
        {capacity !== null && <Text>holds {capacity} h</Text>}
        <button type="button" aria-expanded={why} onClick={() => setWhy(!why)} className="min-h-11 font-semibold underline sm:min-h-0">
          <Text>Why?</Text>
        </button>
      </div>
      {capacity !== null && <Text>{fitSentence(fit(cards, capacity))}</Text>}
      {why && <Text>{rate.why}</Text>}
    </div>
  );
}
