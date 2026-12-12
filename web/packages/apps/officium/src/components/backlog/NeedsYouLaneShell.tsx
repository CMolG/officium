import { UserRound } from "lucide-react";
import type { ReactNode } from "react";

/** The lane's height on a board: a lane with one card is this tall, so an empty or loading one never shifts the board. */
export const LANE_MIN_HEIGHT = "min-h-[130px]";

/** The lane's box when it has nothing to list: the same height a lane with one card has. */
export function NeedsYouLaneShell({ children }: { children: ReactNode }) {
  return (
    <section aria-label="Needs you" className="shrink-0 px-4 py-3 sm:px-6">
      <div className={`flex ${LANE_MIN_HEIGHT} flex-col gap-2 rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-warn-bg)] px-3 py-2.5`}>
        <h2 className="m-0 flex flex-row items-center gap-1.5 text-sm font-bold text-[color:var(--jd-ink)]">
          <UserRound size={14} aria-hidden="true" /> Needs you
        </h2>
        {children}
      </div>
    </section>
  );
}
