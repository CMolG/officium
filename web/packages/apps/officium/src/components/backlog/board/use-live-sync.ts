"use client";

// card://JAVA-1385 [temporary]: moved from Board, which React Compiler skips
"use no memo";

import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, type RefObject } from "react";

import { ApiError } from "../../../lib/backlog/api-error";
import { mergeChanges, type BoardCard, type BoardProjection } from "../../../lib/backlog/board-copy";
import { forgetBoardStore, writeBoardCards, writeBoardHeader } from "../../../lib/backlog/local-store/board-store";
import type { BacklogRepository } from "../../../lib/backlog/repository";
import type { AgentWork, CardChanges, Project } from "../../../lib/backlog/types";
import { getSharing, type SharingSettings } from "../../../lib/configuration/sharing";
import { useCardFlip } from "../../../lib/backlog/use-card-flip";
import type { CardsCopy } from "./use-cards-copy";

export interface LiveSyncInput {
  projectId: string;
  repository: BacklogRepository;
  liftKey: string;
  loadAround: () => Promise<void>;
  copy: CardsCopy;
}

function useBoardAccess(copyKey: string) {
  const scope = useMemo(() => ({ key: copyKey }), [copyKey]);
  const [authority, setAuthority] = useState<{ scope: typeof scope; projection: BoardProjection; showWho?: boolean; checking?: boolean }>();
  const verified = useRef<{ scope: typeof scope; revision: number; projection: BoardProjection } | undefined>(undefined);
  const accessRevisionRef = useRef(0);
  const scopeRef = useRef<typeof scope | null>(null);
  useLayoutEffect(() => {
    scopeRef.current = scope;
    return () => { scopeRef.current = null; };
  }, [scope]);
  const isCurrentScope = useCallback(() => scopeRef.current === scope, [scope]);
  const suspendAccess = useCallback(() => {
    verified.current = undefined;
    setAuthority(undefined);
  }, []);
  const invalidateAccess = useCallback(() => {
    accessRevisionRef.current += 1;
    suspendAccess();
  }, [suspendAccess]);
  const isCurrentAccess = useCallback((revision: number) =>
    isCurrentScope() && revision === accessRevisionRef.current, [isCurrentScope]);
  const maskPresentation = useCallback(() => {
    setAuthority((current) => current?.scope === scope && !current.checking
      ? { ...current, checking: true }
      : current);
  }, [scope]);
  const confirmAccess = useCallback((projection: BoardProjection, sharing: SharingSettings | undefined, revision: number) => {
    if (!isCurrentAccess(revision)) return;
    verified.current = { scope, projection, revision };
    setAuthority({ scope, projection, showWho: sharing?.showWho });
  }, [scope, isCurrentAccess]);
  const verifiedProjection = useCallback((revision: number) => {
    const current = verified.current;
    return current?.scope === scope && current.revision === revision ? current.projection : undefined;
  }, [scope]);
  const current = authority?.scope === scope ? authority : undefined;
  const projection = current?.projection;
  const hideWho = !projection || current?.checking === true || (projection.role === "viewer" && current?.showWho !== true);
  return { scope, projection, hideWho, suspendAccess, invalidateAccess, accessRevisionRef, isCurrentScope, isCurrentAccess, confirmAccess, maskPresentation, verifiedProjection };
}

type SyncDepth = "cards" | "access" | "all";

/** A burst gets one running catch-up and one pending catch-up at the deepest requested scope. */
function useSyncQueue(copyReadRef: RefObject<boolean>, isCurrentScope: () => boolean, sync: (depth: SyncDepth) => Promise<void>, maskPresentation: () => void) {
  const running = useRef<Promise<void> | null>(null);
  const pending = useRef<SyncDepth | null>(null);
  const schedule = useCallback((depth: SyncDepth): Promise<void> => {
    if (!copyReadRef.current || !isCurrentScope()) return Promise.resolve();
    if (pending.current === null || depth === "all" || pending.current === "cards") pending.current = depth;
    if (running.current) return running.current;
    const run = async () => {
      while (pending.current && isCurrentScope()) {
        const now = pending.current;
        pending.current = null;
        await sync(now);
      }
    };
    running.current = run().finally(() => { running.current = null; });
    return running.current;
  }, [copyReadRef, isCurrentScope, sync]);
  const recheckAccess = useCallback(() => {
    maskPresentation();
    return schedule("access");
  }, [maskPresentation, schedule]);
  return { running, schedule, recheckAccess };
}

interface AccessSyncInput {
  projectId: string;
  repository: BacklogRepository;
  asOfRef: RefObject<string | null>;
  projectionRef: RefObject<BoardProjection | null>;
  applyChanges: (revision: number, since: string | null, changes: CardChanges, projection: BoardProjection) => boolean | null;
  isCurrentAccess: (revision: number) => boolean;
  confirmAccess: (projection: BoardProjection, sharing: SharingSettings | undefined, revision: number) => void;
  suspendAccess: () => void;
  setProject: (project: Project) => void;
}

function useSyncAccess({
  projectId, repository, asOfRef, projectionRef, applyChanges, isCurrentAccess, confirmAccess, suspendAccess, setProject,
}: AccessSyncInput) {
  return useCallback(async (revision: number) => {
    const since = asOfRef.current;
    const readProject = repository.getProject(projectId).then(async (answer) => {
      if (!isCurrentAccess(revision)) return { answer, sharing: undefined };
      if (projectionRef.current?.role !== answer.role) suspendAccess();
      else setProject(answer);
      // Sharing is a project setting. Card markers alone cannot detect its changes while offline.
      const sharing = answer.role === "viewer" ? await getSharing(projectId) : undefined;
      if (answer.role === "viewer" && typeof sharing?.version !== "number") {
        throw new Error("Officium couldn’t verify the project’s sharing settings.");
      }
      if (isCurrentAccess(revision) && projectionRef.current?.sharingVersion !== sharing?.version) suspendAccess();
      return { answer, sharing };
    });
    const [{ answer, sharing }, delta] = await Promise.all([
      readProject, repository.listChanges(projectId, since ?? undefined),
    ]);
    if (!isCurrentAccess(revision)) return;
    const sharingVersion = sharing?.version;
    const last = projectionRef.current;
    const projectionChanged = since !== null &&
      (last?.role !== answer.role || last?.sharingVersion !== sharingVersion);
    if (projectionChanged) suspendAccess();
    const changes = projectionChanged ? await repository.listChanges(projectId) : delta;
    const projection = { role: answer.role, sharingVersion };
    const cardsChanged = applyChanges(revision, projectionChanged ? null : since, changes, projection);
    if (cardsChanged === null) return;
    projectionRef.current = projection;
    setProject(answer);
    confirmAccess(projection, sharing, revision);
    return { project: answer, cardsChanged };
  }, [projectId, repository, asOfRef, projectionRef, applyChanges, isCurrentAccess, confirmAccess, suspendAccess, setProject]);
}

/** The board's cards and the agents' work, kept current: the catch-up, its coalescing and the flip of the cards that move. */
export function useLiveSync({ projectId, repository, liftKey, loadAround, copy }: LiveSyncInput) {
  const [project, setProject] = useState<Project | null>(null);
  const { scope, projection, hideWho, suspendAccess, invalidateAccess, accessRevisionRef, isCurrentScope, isCurrentAccess, confirmAccess, maskPresentation, verifiedProjection } =
    useBoardAccess(copy.key);
  const [cards, setCards] = useState<BoardCard[] | null>(null);
  const [working, setWorking] = useState<AgentWork[]>([]);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [accessFailure, setAccessFailure] = useState<{ scope: typeof scope; reason: "refused" | "unavailable" }>();

  // Which cards an agent works on: when it changes, they glide to the top of their column (below).
  const workingKey = useMemo(() => working.map((w) => w.cardId).sort().join(), [working]);

  const flipCommit = useMemo(() => ({ cards, liftKey, workingKey }), [cards, liftKey, workingKey]);
  const { ref: rootRef, snapshot: snapshotCards } = useCardFlip<HTMLDivElement>(flipCommit);

  /*
   * JAVA-45 (user report, 2026-09-24: "it loads everything at once, and flickers"). The board used
   * to re-download every card -- and the meta, the lanes and the whole timesheet -- on every live
   * event, and the edge cuts the live stream every minute, so an idle board reloaded itself every
   * minute. Now it keeps a copy (`local-store/board-store.ts`, in IndexedDB since JAVA-1575) and the
   * server instant it is good as of: the first visit loads in full, and from then on it asks only
   * for what changed since. Only this catch-up writes the cards, so the refs are always what is on screen.
   */
  const cardsRef = useRef<BoardCard[] | null>(null);
  const asOfRef = useRef<string | null>(null);
  const projectionRef = useRef<BoardProjection | null>(null);
  // Where the copy is kept, when it is kept at all: an account's copy, in a repository that keeps one.
  const keptBy = repository.persistent && copy.accountId ? copy.accountId : null;

  /** An obsolete response cannot publish faces or advance the cursor. */
  const applyChanges = useCallback((revision: number, since: string | null, changes: CardChanges, projection: BoardProjection) => {
    if (!isCurrentAccess(revision)) return null;
    const next = since === null ? changes.cards : mergeChanges(cardsRef.current ?? [], changes);
    asOfRef.current = changes.asOf;
    if (next === cardsRef.current) return false;
    // Where every card is right now, taken in the same tick the new positions are set: the cards
    // this change moves glide from here (`use-card-flip.ts`).
    snapshotCards();
    cardsRef.current = next;
    setCards(next);
    if (keptBy) void writeBoardCards(keptBy, projectId, { asOf: changes.asOf, cards: next, projection }).catch(() => {});
    return true;
  }, [projectId, snapshotCards, keptBy, isCurrentAccess]);

  const syncCards = useCallback(async (revision: number, verified: BoardProjection) => {
    const since = asOfRef.current;
    return applyChanges(revision, since, await repository.listChanges(projectId, since ?? undefined), verified);
  }, [applyChanges, projectId, repository]);

  const syncAccess = useSyncAccess({
    projectId, repository, asOfRef, projectionRef, applyChanges, isCurrentAccess, confirmAccess, suspendAccess, setProject,
  });

  /*
   * Everything: on opening, on "Try again", and when the project itself changes. Each answer sets
   * its own state when it arrives: the header does not wait for the cards, nor the cards for the
   * lanes (JAVA-1575). The copy is kept once all of them have answered.
   */
  const loadAll = useCallback(async (revision: number) => {
    const [verified, work] = await Promise.all([
      syncAccess(revision),
      repository.listWorking(projectId).then((answer) => {
        if (isCurrentAccess(revision)) setWorking(answer);
        return answer;
      }),
      loadAround(),
    ]);
    if (keptBy && verified && isCurrentAccess(revision)) {
      void writeBoardHeader(keptBy, projectId, { project: verified.project, working: work }).catch(() => {});
    }
  }, [projectId, repository, syncAccess, loadAround, keptBy, isCurrentAccess]);

  const syncBoard = useCallback(async (depth: SyncDepth) => {
    const revision = accessRevisionRef.current;
    const verified = depth === "cards" ? verifiedProjection(revision) : undefined;
    if (!verified) {
      maskPresentation();
      setAccessFailure(undefined);
    }
    try {
      if (depth === "all") await loadAll(revision);
      else {
        const changed = verified
          ? await syncCards(revision, verified)
          : (await syncAccess(revision))?.cardsChanged;
        if (changed && isCurrentAccess(revision)) await loadAround();
      }
      if (isCurrentAccess(revision)) setLoadError(null);
    } catch (error) {
      if (!isCurrentAccess(revision)) return;
      const refused = error instanceof ApiError && [401, 403, 404].includes(error.status);
      if (refused || !verified) {
        invalidateAccess();
        setAccessFailure({ scope, reason: refused ? "refused" : "unavailable" });
      }
      if (refused) void forgetBoardStore(projectId).catch(() => undefined);
      setLoadError(error instanceof Error ? error.message : "Couldn't reach the Officium API.");
    }
  }, [loadAll, syncAccess, syncCards, loadAround, projectId, invalidateAccess, isCurrentAccess, accessRevisionRef, maskPresentation, verifiedProjection, scope]);
  // The first full load starts from the persisted copy and covers earlier events.
  const copyReadRef = useRef(false);
  const { running, schedule, recheckAccess } = useSyncQueue(copyReadRef, isCurrentScope, syncBoard, maskPresentation);
  const refresh = useCallback(() => schedule("cards"), [schedule]);

  /*
   * The copy paints first, then the network brings it up to date. Nothing is requested while the
   * copy is still being read, so the catch-up always starts from what the copy holds. Once per
   * account and project: a later change of the network's schedule never repaints from the copy.
   * The paint is set in this render (so the first frame already has it); the refs follow in the
   * effect below, before the catch-up starts.
   */
  const settled = copy.state === "ready" || copy.state === "none";
  const [paintedFor, setPaintedFor] = useState<string | null>(null);
  if (settled && paintedFor !== copy.key) {
    setPaintedFor(copy.key);
    setCards(copy.store?.copy?.cards ?? null);
    setProject(copy.store?.header?.project ?? null);
    setWorking(copy.store?.header?.working ?? []);
  }
  const startedFor = useRef<typeof scope | null>(null);
  useEffect(() => {
    copyReadRef.current = settled;
    if (!settled || startedFor.current === scope) return;
    startedFor.current = scope;
    cardsRef.current = copy.store?.copy?.cards ?? null;
    asOfRef.current = copy.store?.copy?.asOf ?? null;
    projectionRef.current = copy.store?.copy?.projection ?? null;
    if (running.current) {
      void running.current.then(() => { if (isCurrentScope()) void schedule("all"); });
    } else {
      void schedule("all");
    }
  }, [copy, settled, schedule, scope, isCurrentScope, running]);

  // Agent work is monitoring (officium-api.md §4.1): it changes on every status line, so it
  // refetches ONLY itself -- `refresh()` re-reads every card's detail, far too much per line.
  const workingKeyRef = useRef(workingKey);
  useEffect(() => {
    workingKeyRef.current = workingKey;
  }, [workingKey]);
  const refreshWorking = useCallback(async () => {
    try {
      const next = await repository.listWorking(projectId);
      if (!isCurrentScope()) return;
      // A card that starts or stops being worked moves in its column: record where every card is
      // first, so it glides. Only then -- a snapshot nothing commits would animate a later change.
      if (next.map((w) => w.cardId).sort().join() !== workingKeyRef.current) snapshotCards();
      setWorking(next);
    } catch {
      // A missed status line is not worth an error banner; the next event or refresh recovers it.
    }
  }, [projectId, repository, snapshotCards, isCurrentScope]);

  const accessError = accessFailure?.scope === scope ? accessFailure.reason : undefined;
  const accessRole = projection?.role;
  const readOnly = !accessRole || accessRole === "viewer";
  return {
    accessRole, sharingVersion: projection?.sharingVersion, hideWho, readOnly, accessError, invalidateAccess, recheckAccess,
    project, setProject, cards, working, loadError, schedule, refresh, refreshWorking, snapshotCards, rootRef,
  };
}

export type LiveSync = ReturnType<typeof useLiveSync>;
