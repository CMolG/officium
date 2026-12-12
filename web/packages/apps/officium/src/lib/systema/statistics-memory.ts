import type { DomainResultRow } from "./statistics";

declare global {
   
  var __OFFICIUM_STATISTICS__: Record<string, Record<string, DomainResultRow>> | undefined;
}

const ARCHITECTURE: DomainResultRow = {
  domain: "architecture",
  score: 64,
  subMetricsJson: JSON.stringify([
    { id: "pattern-layer", value: 80, source: "measured", evidence: "1 topology violation" },
    { id: "modularity", value: null, source: "judged", evidence: "No judge output on this snapshot" },
    { id: "complexity", value: 70, source: "measured", evidence: "ratchet debt 30 over 100 files" },
    { id: "code-health", value: 60, source: "measured", evidence: "debt and dead exports 40 over 100 files" },
  ]),
  modifiersJson: JSON.stringify([{ id: "package-cycle", flat: -10, mult: 1 }]),
  highlightsJson: JSON.stringify([{ id: "layering-held", title: "Layering held on every package", path: null, evidence: null }]),
  insightsJson: JSON.stringify([
    { id: "cycle:ui-sdk", title: "Break the package cycle between ui and sdk", path: "packages/ui", evidence: "packages/ui -> packages/sdk -> packages/ui" },
  ]),
};

const DEMO: Record<string, Record<string, DomainResultRow>> = {
  "snap-sprint-5": { architecture: ARCHITECTURE },
  "snap-sprint-5-tip": { architecture: ARCHITECTURE },
};

/** The in-memory backend's row for a snapshot and domain: what a spec set, else the demo. */
export function memoryStatistics(snapshotId: string, domain: string): DomainResultRow | null {
  return (globalThis.__OFFICIUM_STATISTICS__ ?? DEMO)[snapshotId]?.[domain] ?? null;
}
