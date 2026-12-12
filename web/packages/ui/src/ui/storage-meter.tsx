import { cn } from "../lib/cn";

/*
 * StorageMeter: the bar every product and the account page draw for a storage allowance (Acct-Storage). It draws
 * numbers and a state and decides neither:  comes from  in @javadaba/account (the one rule) and
 * / from the usage answer. The color only echoes the state; the words beside it carry the meaning.
 */

export type StorageMeterState = "ok" | "70" | "90" | "full";

const FILL: Record<StorageMeterState, string> = {
  ok: "bg-[color:var(--jd-accent)]",
  "70": "bg-[color:var(--jd-warn-solid)]",
  "90": "bg-[color:var(--jd-bad)]",
  full: "bg-[color:var(--jd-bad)]",
};

export interface StorageMeterProps {
  used: number;
  total: number;
  state: StorageMeterState;
  label: string;
  className?: string;
}

export function StorageMeter({ used, total, state, label, className }: StorageMeterProps) {
  const share = total > 0 ? Math.min(100, (used / total) * 100) : 0;
  return (
    <span
      role="meter"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={total}
      aria-valuenow={Math.min(used, total)}
      data-storage-state={state}
      className={cn("block h-1.5 w-full overflow-hidden rounded-[var(--radius-jd-pill)] bg-[color:var(--jd-bone)]", className)}
    >
      <span className={cn("block h-full", FILL[state])} style={{ width: `${Math.max(share, used > 0 ? 1 : 0)}%` }} />
    </span>
  );
}
