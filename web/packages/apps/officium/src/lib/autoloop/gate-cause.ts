import type { GateReason } from "./autoloop-types";

/** What closed the gate, by the server's rule: the cause the board names before the rule's own sentence. */
export const GATE_CAUSE: Record<GateReason["rule"], string> = {
  heldByDeploy: "Held by Deploy",
  deployQueue: "Deploy queue full",
  nothingElse: "Nothing else to work",
};
