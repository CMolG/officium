"use client";

import { Archive, Copy, GitBranch, Hourglass, Percent, Trash2, Waypoints } from "lucide-react";

import { useCopy } from "../../lib/i18n/use-copy";
import { minutes } from "../../lib/systema/coverage-columns";
import type { Figures } from "../../lib/systema/coverage-report";
import { StatTile } from "../backlog/StatTile";

/** The figures row: coverage over the measured modules, then the health counts. A figure nothing measured says so, never 0. */
export function CoverageFigures({ figures, measured, total }: { figures: Figures; measured: number; total: number }) {
  const copy = useCopy().systema.coverage.tiles;
  const pct = (v: number | null) => (v === null ? copy.notMeasured : `${v}%`);
  const num = (v: number | null) => (v === null ? copy.notMeasured : String(v));
  return (
    <div className="flex flex-row flex-wrap gap-3" data-testid="figures">
      <StatTile icon={Percent} label={copy.line} value={pct(figures.line)} note={copy.modules(measured, total)} />
      <StatTile icon={GitBranch} label={copy.branch} value={pct(figures.branch)} />
      <StatTile icon={Archive} label={copy.ratchet} value={num(figures.ratchet)} />
      <StatTile icon={Trash2} label={copy.dead} value={num(figures.deadExports)} />
      <StatTile icon={Copy} label={copy.duplication} value={pct(figures.duplication)} />
      <StatTile icon={Waypoints} label={copy.complexity} value={num(figures.complexFunctions)} />
      <StatTile icon={Hourglass} label={copy.debt} value={figures.debtMinutes === null ? copy.notMeasured : minutes(figures.debtMinutes)} />
    </div>
  );
}
