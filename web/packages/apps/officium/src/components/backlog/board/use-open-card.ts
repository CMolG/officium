"use client";

// card://JAVA-1385 [temporary]: moved from Board, which React Compiler skips
"use no memo";

import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, type Dispatch, type RefObject, type SetStateAction } from "react";
import type { useRouter, useSearchParams } from "@javadaba/ui/navigation";

import { ApiError } from "../../../lib/backlog/api-error";
import { canPaintCachedDetail, detailIsFresh, detailRevision, faceShowsPeople, forgetDetail, hasStoredDetail, invalidateCardDetail, loadDetailIndex, readDetail, writeDetail, type StoredDetail } from "../../../lib/backlog/local-store/detail-store";
import { forgetBoardStore, isRefused } from "../../../lib/backlog/local-store/board-store";
import { boardPath, cardPath } from "../../../lib/backlog/search-links";
import { useCurrentAccountId } from "../../../lib/backlog/use-current-account";
import type { BoardCard } from "../../../lib/backlog/board-copy";
import type { BacklogRepository } from "../../../lib/backlog/repository";
import { currentCardFace } from "../card-page-changes";
import type { CardDetail, Role } from "../../../lib/backlog/types";
import { useBoardReplyDraft } from "./use-board-reply-draft";

export interface OpenCardInput {
  projectId: string;
  repository: BacklogRepository;
  cards: BoardCard[] | null;
  accessRole: Role | undefined;
  sharingVersion?: number;
  searchParams: ReturnType<typeof useSearchParams>;
  router: ReturnType<typeof useRouter>;
  /** The Theater plays this board inside the landing, and must not touch the page's address. */
  inTheater: boolean;
}

interface CardSelection {
  keyOrId: string;
  marker: string | null | undefined;
  face?: BoardCard;
  openedAt: number;
  revision: number;
  role: Role | undefined;
  sharingVersion?: number;
  scope: object;
}

const findFace = (cards: BoardCard[] | null, key: string) => cards?.find((card) => card.id === key || card.key === key);

const hidesBody = (face: BoardCard | undefined, role: Role | undefined) =>
  face?.visibility?.level === "redacted" || (role === "viewer" && face?.visibility?.level === "restricted");

interface CardViewState {
  target: CardSelection;
  detail?: CardDetail;
  opening?: BoardCard;
  refreshing?: boolean;
  cached?: StoredDetail;
  notice?: string;
}

interface DetailReaderInput {
  projectId: string;
  repository: BacklogRepository;
  accountId: string | undefined;
  access: RefObject<{ cards: BoardCard[] | null; role: Role | undefined; sharingVersion?: number }>;
  selection: RefObject<CardSelection | null>;
  setView: Dispatch<SetStateAction<CardViewState | undefined>>;
  notFound: (key: string) => void;
  setError: (message: string | null, cardId?: string) => void;
}

function useOpenDetailReader({
  projectId, repository, accountId, access, selection: selectionRef, setView, notFound, setError,
}: DetailReaderInput) {
  return useCallback(async (target: CardSelection, fallback?: Pick<CardViewState, "detail" | "cached">) => {
    const visible = fallback?.detail;
    const current = () => selectionRef.current === target && (!repository.persistent ||
      (access.current.role === target.role && access.current.sharingVersion === target.sharingVersion));
    try {
      const detail = await repository.getCard(projectId, target.keyOrId);
      if (!current()) return;
      const { cards: latest, role } = access.current;
      const hidden = hidesBody(findFace(latest, detail.id), role) ||
        (role === "viewer" && detail.visibility?.level === "restricted");
      if (hidden && detail.visibility?.level !== "redacted") {
        if (accountId && repository.persistent) void forgetDetail(accountId, projectId, detail.id).catch(() => undefined);
        setView(undefined);
        return;
      }
      setView({ target, detail });
      if (accountId && repository.persistent && role) {
        if (detail.visibility?.level === "redacted") {
          void forgetDetail(accountId, projectId, detail.id).catch(() => undefined);
        } else {
          void writeDetail(accountId, projectId, detail, role, Date.now(), target.openedAt,
            () => current() && detailRevision(projectId) === target.revision,
            target.sharingVersion,
          ).catch(() => undefined);
        }
      }
    } catch (error) {
      if (!current()) return;
      const refused = error instanceof ApiError && (error.status === 401 || error.status === 403);
      const missing = error instanceof ApiError && error.status === 404;
      if (!visible || refused || missing) {
        selectionRef.current = null;
        setView(undefined);
        if (accountId && repository.persistent) {
          if (refused) void forgetBoardStore(projectId).catch(() => undefined);
          if (missing) {
            const id = visible?.id ?? findFace(access.current.cards, target.keyOrId)?.id;
            const removal = id ? forgetDetail(accountId, projectId, id) : invalidateCardDetail(projectId, target.keyOrId);
            void removal.catch(() => undefined);
          }
        }
        notFound(target.keyOrId);
      } else {
        setView({ target, detail: visible, cached: fallback?.cached, notice: "Close and reopen the card to check again." });
        setError("Couldn't refresh this card; what shows may be out of date.", visible.id);
      }
    }
  }, [projectId, repository, accountId, access, selectionRef, setView, notFound, setError]);
}

function useCardDeepLink(
  { cards, projectId, repository, router, searchParams, inTheater }: Omit<OpenCardInput, "accessRole">,
  notFound: (key: string) => void,
) {
  // Opening a card here never touches the address (JAVA-1567): the modal keeps the board's route
  // and the card's own page is a page of its own. The older deep links still work
  // (`?card=<id-or-key>`, from Memorandum, bookmarks, the desktop's `view=card`,
  // `doc://contracts/desktop-deeplinks` §6): they go to that page. A card that is not on the
  // board -- a completed one -- still resolves: `getCard` takes the key as well as the id.
  useEffect(() => {
    const cardParam = searchParams.get("card");
    if (!cardParam || cards === null || inTheater) return;
    const match = cards.find((c) => c.id === cardParam || c.key === cardParam);
    void (match ? Promise.resolve(match.key) : repository.getCard(projectId, cardParam).then((c) => c.key))
      .then((key) => {
        router.replace(cardPath(projectId, key));
      })
      .catch(() => {
        notFound(cardParam);
        router.replace(boardPath(projectId));
      });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cards]);
}

function useOpenCardNotice() {
  const [error, setErrorMessage] = useState<string | null>(null);
  const [errorCardId, setErrorCardId] = useState<string | null>(null);
  const setError = useCallback((message: string | null, cardId?: string) => {
    setErrorMessage(message);
    setErrorCardId(message === null ? null : (cardId ?? null));
  }, []);

  const notFound = useCallback((key: string) => {
    setError(`Card ${key} doesn't exist in this project, or it was deleted. Check the key, or pick the card on the board.`);
  }, [setError]);

  return { error, errorCardId, setError, notFound };
}

function useApplyCardWrite(
  selectionRef: DetailReaderInput["selection"],
  access: DetailReaderInput["access"],
  setView: DetailReaderInput["setView"],
  scope: object,
  persistent: boolean | undefined,
  accessRole: Role | undefined,
) {
  return useCallback((detail: CardDetail) => {
    const current = selectionRef.current;
    if (current?.scope !== scope || (current.keyOrId !== detail.id && current.keyOrId !== detail.key)) return;
    if (persistent && (!accessRole || access.current.role !== accessRole || accessRole === "viewer")) return;
    const target = { ...current };
    selectionRef.current = target;
    setView({ target, detail });
  }, [selectionRef, access, setView, scope, persistent, accessRole]);
}

/** The open card, the board's error banner, and the deep link that opens a card on arrival. */
export function useOpenCard({ projectId, repository, cards, accessRole, sharingVersion, searchParams, router, inTheater }: OpenCardInput) {
  const accountId = useCurrentAccountId();
  const scope = useMemo(() => ({ accountId, projectId, repository }), [accountId, projectId, repository]);
  const { error, errorCardId, setError, notFound } = useOpenCardNotice();
  const [view, setView] = useState<CardViewState>();

  const selection = useRef<CardSelection | null>(null);
  const access = useRef({ cards, role: accessRole, sharingVersion });
  useLayoutEffect(() => {
    access.current = { cards, role: accessRole, sharingVersion };
  }, [cards, accessRole, sharingVersion]);
  useLayoutEffect(() => () => { selection.current = null; }, [scope]);

  useEffect(() => {
    if (repository.persistent) void loadDetailIndex().catch(() => undefined);
  }, [repository]);

  const readFromServer = useOpenDetailReader({ projectId, repository, accountId, access, selection, setView, notFound, setError });

  const openCard = useCallback(async (keyOrId: string) => {
    const face = findFace(cards, keyOrId);
    const target = { keyOrId, face, marker: face?.changedAt, role: accessRole, sharingVersion, openedAt: Date.now(), revision: detailRevision(projectId), scope };
    selection.current = target;
    setError(null);
    const keeps = repository.persistent && accountId !== undefined && face !== undefined && !isRefused(projectId);
    const worthReading = keeps && accessRole && !hidesBody(face, accessRole) && hasStoredDetail(accountId, projectId, face.id) !== false;
    setView({ target, opening: worthReading ? undefined : face });
    if (repository.persistent && !accessRole) return;
    if (keeps && hidesBody(face, accessRole)) {
      void forgetDetail(accountId, projectId, face.id).catch(() => undefined);
    }
    const stored = worthReading ? await readDetail(accountId, projectId, face.id).catch(() => null) : null;
    if (selection.current !== target) return;
    const verified = stored?.role === "viewer" && accessRole === "viewer" && face
      ? await currentCardFace(repository, projectId, face.key).catch(() => null)
      : undefined;
    if (selection.current !== target || (repository.persistent &&
      (access.current.role !== target.role || access.current.sharingVersion !== target.sharingVersion))) return;
    const currentFace = findFace(access.current.cards, keyOrId);
    const cacheFace = verified === undefined ? currentFace : currentFace === face ? verified ?? undefined : undefined;
    const visible = stored && !isRefused(projectId) && detailRevision(projectId) === target.revision &&
      canPaintCachedDetail(stored, cacheFace, accessRole, sharingVersion);
    target.face = currentFace;
    target.marker = currentFace?.changedAt;
    if (visible && stored) {
      const refreshing = !detailIsFresh(stored, cacheFace, Date.now());
      setView({ target, detail: stored.detail, cached: stored, refreshing });
      if (!refreshing) return;
    } else {
      if (stored && accountId && currentFace && !canPaintCachedDetail(stored, cacheFace, accessRole, sharingVersion)) {
        void forgetDetail(accountId, projectId, stored.detail.id).catch(() => undefined);
      }
      setView({ target, opening: currentFace });
    }
    await readFromServer(target, visible && stored ? { detail: stored.detail, cached: stored } : undefined);
  }, [projectId, repository, cards, accountId, accessRole, sharingVersion, scope, readFromServer, setError]);

  const scoped = view?.target.scope === scope ? view : undefined;
  const detail = scoped?.detail;
  const face = detail && findFace(cards, detail.id);
  const accessChanged = repository.persistent && Boolean(scoped &&
    (scoped.target.role !== accessRole || scoped.target.sharingVersion !== sharingVersion));
  const previousFace = scoped?.target.face;
  const visibilityChanged = Boolean(previousFace && face && (
    (previousFace.visibility?.level ?? "open") !== (face.visibility?.level ?? "open") ||
    (accessRole === "viewer" && faceShowsPeople(face) !== faceShowsPeople(previousFace))
  ));
  const hidden = accessChanged || Boolean(detail && detail.visibility?.level !== "redacted" && (
    hidesBody(face, accessRole) || (accessRole === "viewer" && detail.visibility?.level === "restricted") ||
    (scoped?.cached && (!face || visibilityChanged))
  ));
  const replyDraft = useBoardReplyDraft(cards, scoped?.refreshing || scoped?.notice ? undefined : detail,
    Boolean(scoped) && !accessChanged && accessRole !== "viewer" && (!repository.persistent || Boolean(accessRole)));
  const [, setDraft] = replyDraft;
  useEffect(() => {
    const current = selection.current;
    if (!current || !scoped || current.scope !== scope) return;
    if (accessChanged) {
      const opening = findFace(cards, current.keyOrId);
      const target = { ...current, face: opening, marker: opening?.changedAt, role: accessRole, sharingVersion };
      selection.current = target;
      setView({ target, opening });
      if (accessRole) void readFromServer(target);
      return;
    }
    if (!detail || (current.marker === face?.changedAt && !visibilityChanged && !hidden)) return;
    const target = { ...current, face, keyOrId: detail.id, marker: face?.changedAt };
    if (!visibilityChanged && !hidden && face?.changedAt === detail.changedAt) {
      current.face = face;
      current.marker = face?.changedAt;
      return;
    }
    selection.current = target;
    if (hidden || visibilityChanged) {
      if (accountId && repository.persistent) void forgetDetail(accountId, projectId, detail.id).catch(() => undefined);
      setView({ target, opening: face || undefined });
    } else {
      setView({ target, detail, refreshing: true, cached: scoped.cached });
    }
    void readFromServer(target, hidden || visibilityChanged ? undefined : scoped);
  }, [face, accessRole, sharingVersion, detail, hidden, accessChanged, visibilityChanged, scope, scoped, cards, accountId, projectId, repository, readFromServer]);

  useCardDeepLink({ cards, projectId, repository, router, searchParams, inTheater }, notFound);

  const afterWrite = useApplyCardWrite(selection, access, setView, scope, repository.persistent, accessRole);

  const closeCard = useCallback(() => {
    selection.current = null;
    setView(undefined);
    setDraft(null);
  }, [setDraft]);

  return {
    hasSelection: Boolean(scoped),
    selectedDetail: hidden ? null : detail ?? null,
    opening: accessChanged ? (findFace(cards, scoped?.target.keyOrId ?? "") ?? null)
      : scoped?.opening ?? (hidden ? face || null : null),
    refreshing: !hidden && Boolean(scoped?.refreshing),
    notice: hidden ? undefined : scoped?.notice,
    replyDraft,
    afterWrite, error, errorCardId, setError, openCard, closeCard,
  };
}

export type OpenCard = ReturnType<typeof useOpenCard>;
