/**
 * The facts about Officium Local, the free self-hosted edition, said once. The product page reads them;
 * `e2e/editions-readme-sync-units.spec.ts` checks them against the "Local or Cloud" table of
 * `scripts/oss/officium/overlay/README.md`, so the page claims nothing the README does not.
 * The licence is source-available (Elastic License 2.0), not an OSI-approved licence: the wording never claims otherwise.
 */
export const OFFICIUM_LOCAL = {
  repoUrl: "https://github.com/CMolG/officium",
  repoLabel: "Officium Local on GitHub",
  licence: "Elastic License 2.0",
  summary: "One person, one machine, Docker Compose: the same board and the same MCP server, with your data staying on your machine.",
} as const;

export interface EditionRow {
  feature: string;
  local: boolean;
  cloud: boolean;
}

/** The README's "Local or Cloud" table, row for row. */
export const EDITION_ROWS: readonly EditionRow[] = [
  { feature: "Board, cards, epics, sprints, workflow contracts", local: true, cloud: true },
  { feature: "MCP server for agents (cards.next, review send-backs, Needs you)", local: true, cloud: true },
  { feature: "Epic checkpoints, role matrix, docs", local: true, cloud: true },
  { feature: "Export agent runs as OpenTelemetry traces", local: true, cloud: true },
  { feature: "Runs on your machine, your data stays there", local: true, cloud: false },
  { feature: "Teams: organizations, members, invitations and sharing", local: false, cloud: true },
  { feature: "One account across devices, nothing to host or back up", local: false, cloud: true },
  { feature: "Real-time presence and collaborative editing of docs", local: false, cloud: true },
  { feature: "Email notifications, and forms to answer Needs you cards", local: false, cloud: true },
  { feature: "GitHub integration and a CI integration gate", local: false, cloud: true },
  { feature: "Changelog and test history from your pipeline", local: false, cloud: true },
  { feature: "Usage, cost and time reports", local: false, cloud: true },
  { feature: "Queue cards from the board straight into a running agent window", local: false, cloud: true },
];

/** What only the Cloud has. */
export const CLOUD_ONLY_ROWS = EDITION_ROWS.filter((row) => row.cloud && !row.local);
