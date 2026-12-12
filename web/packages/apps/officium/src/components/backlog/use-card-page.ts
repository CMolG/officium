"use client";

import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";

import { getSharing, type SharingSettings } from "../../lib/configuration/sharing";
import { ApiError } from "../../lib/backlog/api-error";
import { forgetBoardStore, isRefused } from "../../lib/backlog/local-store/board-store";
import { canPaintCachedDetail, detailIsFresh, detailRevision, faceShowsPeople, forgetDetail, hasProjectDetails, invalidateCardDetail, readDetail, writeDetail } from "../../lib/backlog/local-store/detail-store";
import { useCurrentAccountId } from "../../lib/backlog/use-current-account";
import type { BacklogRepository } from "../../lib/backlog/repository";
import type { AgentWork, Assignee, Card, CardDetail, Role } from "../../lib/backlog/types";

import { currentCardFace, followCardPage } from "./card-page-changes";

export type CardPageState =
  | { phase: "loading" }
  | { phase: "missing" }
  | { phase: "error"; message: string }
  | { phase: "ready"; detail: CardDetail; assignees: Assignee[]; agentWork: AgentWork | undefined; readOnly: boolean; hideWho: boolean; refreshing: boolean; notice?: string };

const loading: CardPageState = { phase: "loading" };

const isRefusal = (error: unknown) =>
  error instanceof ApiError && (error.status === 401 || error.status === 403);
const isMissing = (error: unknown) =>
  (error instanceof ApiError && error.status === 404) || (error instanceof Error && error.message === "card_not_found");

function createPageView(
  show: (state: CardPageState) => void,
  metadata: () => { role?: Role; sharing?: SharingSettings; checkingAccess: boolean; assignees: Assignee[]; working: AgentWork[] },
) {
  let detail: CardDetail | undefined;
  let refreshing = false;
  let notice: string | undefined;

  const render = () => {
    if (!detail) return;
    const { role, sharing, checkingAccess, assignees, working } = metadata();
    show({
      phase: "ready", detail, assignees, notice, refreshing,
      agentWork: working.find((work) => work.cardId === detail?.id),
      readOnly: !role || role === "viewer" || detail.visibility?.level === "redacted",
      hideWho: checkingAccess || !role || detail.visibility?.level === "redacted" ||
        (role === "viewer" && sharing?.showWho !== true),
    });
  };

  return {
    get detail() { return detail; },
    render,
    show(next: CardDetail, pending: boolean) {
      detail = next;
      refreshing = pending;
      notice = undefined;
      render();
    },
    clear(state: CardPageState) { detail = undefined; show(state); },
    fail(message: string) {
      refreshing = false;
      notice = message;
      if (detail) render();
      else show({ phase: "error", message });
    },
  };
}

interface CardPageRun {
  projectId: string;
  cardKey: string;
  repository: BacklogRepository;
  account: string | undefined;
  retry: boolean;
  canCommit: () => boolean;
  show: (state: CardPageState) => void;
  setWriteHandler: (handler: (detail: CardDetail) => void) => void;
}

async function getProjectProjection(repository: BacklogRepository, projectId: string, account: string | undefined, alive: () => boolean) {
  try {
    const { role } = await repository.getProject(projectId);
    const sharing = role === "viewer" && alive()
      ? await getSharing(projectId).catch((error: unknown) => {
        if (isRefusal(error) || isMissing(error)) throw error;
        return undefined;
      })
      : undefined;
    return { role, sharing: typeof sharing?.version === "number" ? sharing : undefined };
  } catch (error) {
    if (isRefusal(error) || isMissing(error)) {
      if (account && alive()) void forgetBoardStore(projectId).catch(() => undefined);
      throw error;
    }
    // A successful detail GET can still render while project metadata is unavailable.
    return {};
  }
}

function cardChange(face: Card | null, detail: CardDetail, role: Role | undefined) {
  if (!face || face.id !== detail.id) return "hide";
  if (face.visibility?.level === "redacted") return detail.visibility?.level === "redacted" ? "same" : "hide";
  if (role === "viewer" && faceShowsPeople(face) !== faceShowsPeople(detail)) return "hide";
  return face.changedAt && face.changedAt === detail.changedAt ? "same" : "refresh";
}

async function verifyCachedFace(repository: BacklogRepository, projectId: string, key: string, access: Promise<void>) {
  const match = currentCardFace(repository, projectId, key).catch((error: unknown) => {
    if (isRefusal(error) || isMissing(error)) throw error;
    return null;
  });
  const [face] = await Promise.all([match, access]);
  return face;
}

async function reportPageError(error: unknown, page: ReturnType<typeof createPageView>, account: string | undefined, projectId: string, cardKey: string) {
  if (!isRefusal(error) && !isMissing(error)) {
    page.fail(error instanceof Error ? error.message : "Something went wrong.");
    return;
  }
  page.clear({ phase: "missing" });
  if (!account) return;
  const clear = isRefusal(error) ? forgetBoardStore(projectId) : invalidateCardDetail(projectId, cardKey);
  await clear.catch(() => undefined);
}

function cardPageWorking(read: () => Promise<AgentWork[]>, render: () => void, alive: () => boolean) {
  let items: AgentWork[] = [];
  let revision = 0;
  return {
    get items() { return items; },
    clear() {
      revision += 1;
      items = [];
    },
    read() {
      const request = ++revision;
      void read().then((work) => {
        if (!alive() || request !== revision) return;
        items = work;
        render();
      }, () => undefined);
    },
  };
}

function startCardPage({ projectId, cardKey, repository, account, retry, canCommit, show, setWriteHandler }: CardPageRun) {
  const openedAt = Date.now();
  let stopped = false;
  let role: Role | undefined;
  let sharing: SharingSettings | undefined;
  let checkingAccess = false;
  let assignees: Assignee[] = [];
  const page = createPageView((state) => {
    if (alive()) show(state);
  }, () => ({ role, sharing, checkingAccess, assignees, working: working.items }));
  let writing = 0;
  let accessChanged = false;
  const openedRevision = detailRevision(projectId);
  const alive = () => !stopped && canCommit();
  const working = cardPageWorking(() => repository.listWorking(projectId), page.render, alive);

  const fail = (error: unknown) =>
    alive() ? reportPageError(error, page, account, projectId, cardKey) : Promise.resolve();

  const readBody = async (access?: Promise<void>) => {
    const beforeWrite = writing;
    stream.snapshotStarted();
    if (access) await access;
    if (!alive() || beforeWrite !== writing || accessChanged) return;
    const requestRevision = detailRevision(projectId);
    const detail = await repository.getCard(projectId, cardKey);
    if (!alive() || beforeWrite !== writing || accessChanged) return;
    page.show(detail, false);
    if (account && detail.visibility?.level === "redacted") {
      await forgetDetail(account, projectId, detail.id).catch(() => undefined);
    } else if (account && role) {
      void writeDetail(account, projectId, detail, role, Date.now(), openedAt,
        () => alive() && writing === beforeWrite && !accessChanged && detailRevision(projectId) === requestRevision,
        sharing?.version,
      ).catch(() => undefined);
    }
  };

  const clearAccess = () => {
    accessChanged = true;
    writing += 1;
    working.clear();
    page.clear(loading);
    if (account) void invalidateCardDetail(projectId, cardKey).catch(() => undefined);
  };
  const stream = followCardPage({
    projectId, repository,
    onAccessChange: clearAccess,
    async refreshAccess() {
      const wasChanged = accessChanged;
      accessChanged = false;
      checkingAccess = true;
      page.render();
      const next = await getProjectProjection(repository, projectId, account, alive);
      if (!alive() || accessChanged) return true;
      const changed = wasChanged || role !== next.role || sharing?.version !== next.sharing?.version ||
        sharing?.showWho !== next.sharing?.showWho;
      if (changed && !wasChanged) clearAccess();
      ({ role, sharing } = next);
      checkingAccess = false;
      if (!changed) {
        page.render();
        return false;
      }
      accessChanged = false;
      working.read();
      await readBody();
      return true;
    },
    async checkFace() {
      if (!alive() || !page.detail || accessChanged) return;
      const before = page.detail;
      const face = await currentCardFace(repository, projectId, cardKey);
      if (!alive() || page.detail !== before || accessChanged) return;
      const change = cardChange(face, before, role);
      if (change === "same") return;

      if (change === "hide") {
        page.clear(loading);
        if (account) await forgetDetail(account, projectId, before.id).catch(() => undefined);
      } else {
        page.show(before, true);
      }
      if (alive() && !accessChanged) await readBody();
    },
    onError: fail,
  });

  setWriteHandler((detail) => {
    if (!alive() || !role || role === "viewer" || !page.detail || accessChanged || detail.id !== page.detail.id) return;
    writing += 1;
    page.show(detail, false);
  });

  const access = getProjectProjection(repository, projectId, account, alive).then((next) => {
    if (alive() && !accessChanged) ({ role, sharing } = next);
  });
  const open = async () => {
    if (account && !retry && !isRefused(projectId) && await hasProjectDetails(account, projectId).catch(() => false)) {
      if (!alive() || accessChanged || isRefused(projectId)) return;
      stream.snapshotStarted();
      const face = await verifyCachedFace(repository, projectId, cardKey, access);
      if (!alive() || accessChanged || isRefused(projectId)) return;
      if (face && role) {
        const stored = await readDetail(account, projectId, face.id).catch(() => null);
        if (!alive() || accessChanged || isRefused(projectId)) return;
        if (stored && !canPaintCachedDetail(stored, face, role, sharing?.version)) {
          await forgetDetail(account, projectId, face.id).catch(() => undefined);
        } else if (stored && detailRevision(projectId) === openedRevision) {
          const refreshing = !detailIsFresh(stored, face, Date.now());
          page.show(stored.detail, refreshing);
          if (!refreshing) return;
        }
      }
    }
    if (alive() && !accessChanged) await readBody(access);
  };

  void Promise.all([access, open()]).catch(fail).finally(stream.settled);
  void repository.getProjectMeta(projectId).then((meta) => { assignees = meta.assignees; page.render(); }, () => undefined);
  working.read();
  return () => {
    stopped = true;
    stream.close();
  };
}

/** Reads the standalone card page and follows changes on the shared project stream. */
export function useCardPage(projectId: string, cardKey: string, repository: BacklogRepository) {
  const accountId = useCurrentAccountId();
  const scope = useMemo(() => ({ accountId, projectId, cardKey, repository }), [accountId, projectId, cardKey, repository]);
  const [view, setView] = useState<{ scope: object; state: CardPageState }>();
  const [attempt, setAttempt] = useState(0);
  const currentScope = useRef<object | null>(null);
  const applyWrite = useRef<((detail: CardDetail) => void) | null>(null);
  // Cleanup at commit so a settled promise cannot write under a scope that just left the screen.
  useLayoutEffect(() => {
    currentScope.current = scope;
    return () => { currentScope.current = null; applyWrite.current = null; };
  }, [scope, attempt]);

  useEffect(() => {
    if (repository.persistent && !accountId) return;
    const canCommit = () => currentScope.current === scope;
    return startCardPage({
      repository, projectId, cardKey, account: repository.persistent ? accountId : undefined,
      retry: attempt > 0, canCommit,
      show: (state) => setView({ scope, state }),
      setWriteHandler: (write) => { applyWrite.current = write; },
    });
  }, [accountId, attempt, cardKey, projectId, repository, scope]);

  const retry = useCallback(() => {
    setView({ scope, state: loading });
    setAttempt((n) => n + 1);
  }, [scope]);
  const setDetail = useCallback((detail: CardDetail) => {
    if (currentScope.current === scope) applyWrite.current?.(detail);
  }, [scope]);
  return { state: view?.scope === scope ? view.state : loading, retry, setDetail };
}
