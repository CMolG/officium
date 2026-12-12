// The autoloop's remote switch on the wire (card://JAVA-1528): `autoloop.status` and its REST twin.

/** The most active of your loops on the project: none beating, waiting in standby, or working cards. */
export type AutoloopState = "offline" | "idle" | "running";

export type AutoloopCommand = "start" | "stop";

/** card://JAVA-2233: an environment fault the machine's watcher reports, and how far its repair got. */
export type AutoloopFaultKind = "wsl-hung" | "loop-stalled" | "docker-down" | "dev-api-down";
export type AutoloopFaultPhase = "open" | "recovering" | "gave-up";
export type AutoloopFaultRung = "stop-loop" | "wsl-shutdown" | "reset-service" | "restore";

export interface AutoloopFault {
  kind: AutoloopFaultKind;
  phase: AutoloopFaultPhase;
  rung: AutoloopFaultRung | null;
  since: string;
}

/** card://JAVA-2292: the loop's other slots are paused so a heavy test run has the machine; slot is null for a person's run. */
export interface AutoloopPause {
  slot: number | null;
  card: string | null;
  since: number;
}

export interface AutoloopLoop {
  machine: string;
  state: AutoloopState;
  lastBeatAt: string;
  slots: number | null;
  target: string | null;
  pending: AutoloopCommand | null;
  /** Absent from an older server, null when the machine's watcher reports nothing. */
  fault?: AutoloopFault | null;
  /** Absent from an older server, null when no heavy run holds the machine. */
  pause?: AutoloopPause | null;
}

/** Why the gate is shut: one rule of the server's integration gate, with the cards that trip it. */
export interface GateReason {
  rule: "heldByDeploy" | "deployQueue" | "nothingElse";
  message: string;
  cards: string[];
}

/** card://JAVA-1820: while `open`, the work the loop needs sits on the control branch, not in main, and a person merges it. */
export interface GateView {
  open: boolean;
  reasons: GateReason[];
  branch: string | null;
  compareUrl: string | null;
  wallCard: string | null;
}

export interface AutoloopStatus {
  projectId: string;
  state: AutoloopState;
  /** The order the next beat takes, null when none is queued. */
  pending: AutoloopCommand | null;
  loops: AutoloopLoop[];
  /** Absent from an older server, null when the project has none: both read as no gate. */
  gate?: GateView | null;
}

export interface AutoloopClient {
  status(projectId: string): Promise<AutoloopStatus>;
  start(projectId: string): Promise<AutoloopStatus>;
  stop(projectId: string): Promise<AutoloopStatus>;
  /** Calls `onChange` when the server says the project's loops changed (or the stream reopened). */
  subscribe(projectId: string, onChange: () => void): () => void;
}
