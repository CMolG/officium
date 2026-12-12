import type { BacklogRepository } from "../../lib/backlog/repository";
import type { ChangeEvent } from "../../lib/backlog/types";

/** The exact-key list supplies one current face without downloading the board's overlap window. */
export async function currentCardFace(repository: BacklogRepository, projectId: string, cardKey: string) {
  const page = await repository.listCards(projectId, { jql: `key in (${JSON.stringify(cardKey)})`, limit: 1 });
  return page.items.find((card) => card.key === cardKey) ?? null;
}

interface CardPageChanges {
  projectId: string;
  repository: BacklogRepository;
  onAccessChange: () => void;
  refreshAccess: () => Promise<boolean>;
  checkFace: () => Promise<void>;
  onError: (error: unknown) => Promise<void>;
}

/** Coalesces project events and queues changes until the page has its first snapshot. */
export function followCardPage({
  projectId, repository, onAccessChange, refreshAccess, checkFace, onError,
}: CardPageChanges) {
  let stopped = false;
  let running = true;
  let pending = false;
  let accessChanged = false;
  let checkRole = false;
  let confirmedStream = false;
  let snapshotStarted = false;

  async function catchUp() {
    if (running) return;
    running = true;
    try {
      while (pending && !stopped) {
        pending = false;
        const recheck = checkRole;
        checkRole = false;
        accessChanged = false;
        try {
          if (recheck && await refreshAccess()) continue;
          if (!stopped && !accessChanged) await checkFace();
        } catch (error) {
          if (!stopped && !accessChanged) await onError(error);
        }
      }
    } finally {
      running = false;
    }
  }

  const wake = () => { pending = true; void catchUp(); };
  const onEvent = (event: ChangeEvent) => {
    if (event.type === "member.changed" || event.type === "project.sharing") {
      accessChanged = true;
      checkRole = true;
      onAccessChange();
      wake();
    } else if (event.type === "stream.ready") {
      checkRole = true;
      wake();
    } else if (event.cardId && event.type !== "card.working" && event.type !== "card.queue") {
      wake();
    }
  };

  const unsubscribe = repository.subscribe(projectId, onEvent, (status) => {
    // The channel skips the first ready event for new listeners. The status signal
    // closes the gap between the first read and the stream becoming available.
    if (status === "live" && !confirmedStream) {
      confirmedStream = true;
      if (snapshotStarted) wake();
    }
  });

  return {
    snapshotStarted() { snapshotStarted = true; },
    settled() { running = false; void catchUp(); },
    close() { stopped = true; unsubscribe(); },
  };
}
