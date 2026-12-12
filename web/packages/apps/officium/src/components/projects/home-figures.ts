import type { HomeFigures as Figures } from "../../lib/backlog/home-metrics";
import type { Card } from "../../lib/backlog/types";

interface Figure {
  label: string;
  value: string;
  help: string;
}

/** "Oldest: 2 days" from the instants of what waits, or nothing when nothing does. */
function oldestWaiting(cards: readonly Card[], now: number): string {
  const oldest = Math.min(...cards.map((c) => Date.parse(c.updatedAt)).filter((t) => !Number.isNaN(t)));
  if (!Number.isFinite(oldest)) return "";
  const days = Math.floor((now - oldest) / 86_400_000);
  return days < 1 ? "Oldest: today" : `Oldest: ${days} ${days === 1 ? "day" : "days"}`;
}

export function figuresOf(figures: Figures | null, waiting: readonly Card[], now: number): Figure[] {
  const out: Figure[] = [];
  if (figures?.doneThisWeek != null) {
    const diff = figures.doneThisWeek - (figures.doneLastWeek ?? 0);
    out.push({
      label: "Cards done this week",
      value: String(figures.doneThisWeek),
      help: diff === 0 ? "Same as last week" : `${Math.abs(diff)} ${diff > 0 ? "more" : "fewer"} than last week`,
    });
  }
  if (figures?.cycleTimeDays != null) {
    out.push({ label: "Cycle time", value: `${figures.cycleTimeDays} d`, help: "From Doing to Review, last 30 days" });
  }
  if (figures?.agentShare != null) {
    out.push({ label: "Done by agents", value: `${figures.agentShare}%`, help: `People: ${100 - figures.agentShare}%` });
  }
  if (figures?.hoursThisSprint != null) {
    out.push({ label: "Hours logged", value: `${figures.hoursThisSprint} h`, help: "This sprint, all projects" });
  }
  const count = figures?.waitingOnYou ?? waiting.length;
  if (figures?.waitingOnYou != null || count > 0) {
    out.push({ label: "Waiting on you", value: String(count), help: count > 0 ? oldestWaiting(waiting, now) : "" });
  }
  return out;
}
