import type { Actor } from "./types";

/**
 * The demo backlog's people, apart from its seed cards: the signed-in app reads `YOU` for the
 * session's own name, and importing it from the seed file put every seed card in its initial chunks.
 */

export function person(accountId: string, name: string): Actor {
  return { kind: "person", accountId, name, agentName: null };
}

export const YOU = person("acc-you", "You");
export const ANA = person("acc-ana", "Ana Reyes");
export const MARCUS = person("acc-marcus", "Marcus Cole");
export const JONAH = person("acc-jonah", "Jonah Fischer");
export const PRIYA = person("acc-priya", "Priya Shah");
export const LENA = person("acc-lena", "Lena Ortiz");
export const QA = person("acc-qa", "QA Guild");
