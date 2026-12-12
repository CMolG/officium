import type { BoardCard } from "../board-copy";
import type { CardDetail, Role } from "../types";
import { idbDeleteWhere, idbGet, idbKeys, idbTrim, idbUpdate } from "./idb";
import { isRefused } from "./board-store";

/** A card's detail as the browser kept it, and when it was read (JAVA-1634). */
export interface StoredDetail {
  detail: CardDetail;
  readAt: number;
  role?: Role;
  sharingVersion?: number;
  lastOpenedAt?: number;
}

/** How long a cached detail is trusted without the server's say: what the change marker cannot see (project-wide inputs) is bounded by it. */
export const DETAIL_TTL_MS = 5 * 60_000;
/** Details kept per project; the least recently opened go first. */
export const DETAILS_PER_PROJECT = 300;

/**
 * Whether a cached detail may stand without a re-read: the card's face carries the same change
 * marker, it was read under five minutes ago, and it is no epic (an epic's detail shows other
 * cards' status, which its own marker does not follow).
 */
export function detailIsFresh(stored: StoredDetail, face: Pick<BoardCard, "changedAt" | "category"> | undefined, now: number): boolean {
  if (!face?.changedAt || stored.detail.changedAt !== face.changedAt) return false;
  if (face.category === "epic" || stored.detail.category === "epic") return false;
  return now - stored.readAt < DETAIL_TTL_MS;
}

/** CardSharing masks the creator and updater together with the other actor fields. */
export function faceShowsPeople(face: Pick<BoardCard, "createdBy" | "updatedBy">): boolean {
  return Boolean(face.createdBy?.accountId && face.createdBy.name &&
    face.updatedBy?.accountId && face.updatedBy.name);
}

/** The saved body and the current face must agree about who is allowed to see the detail. */
export function canPaintCachedDetail(stored: StoredDetail, face: BoardCard | undefined, role: Role | undefined, sharingVersion?: number): boolean {
  if (!face || !role || stored.role !== role || stored.detail.id !== face.id) return false;
  const level = face.visibility?.level ?? "open";
  if (level !== (stored.detail.visibility?.level ?? "open") || level === "redacted") return false;
  if (role !== "viewer") return true;
  // The face checks visibility and masking, while the verified sharing version covers nested fields.
  return level === "open" && sharingVersion !== undefined && stored.sharingVersion === sharingVersion &&
    faceShowsPeople(face) === faceShowsPeople(stored.detail);
}

const revisions = new Map<string, number>();
export const detailRevision = (projectId: string): number => revisions.get(projectId) ?? 0;

/** HTTP writes can use a UUID or a key. Evict matching records even when no board copy is mounted. */
export async function invalidateCardDetail(projectId: string, keyOrId: string): Promise<void> {
  revisions.set(projectId, detailRevision(projectId) + 1);
  const suffix = `:${keyOrId}:${projectId}`;
  for (const key of known ?? []) {
    if (key.endsWith(suffix)) known?.delete(key);
  }
  await idbDeleteWhere("details", (key, value) =>
    key.endsWith(suffix) || (key.endsWith(`:${projectId}`) &&
      (value as StoredDetail | undefined)?.detail.key === keyOrId.toUpperCase()),
  );
}

/** `<account>:<card>:<project>`: the board store's two sweeps (sign-out, a refused project) reach it by account and by project suffix. */
const keyOf = (accountId: string, projectId: string, cardId: string) => `${accountId}:${cardId}:${projectId}`;

/**
 * The keys this tab knows to be stored, so a card never opened skips the IndexedDB read and its request
 * starts at once (measured: that read delayed a first open by about 70 ms). It is only a hint: a key
 * another tab wrote is missing (a miss, so the full read), a key since trimmed or cleared is still
 * there (the read finds nothing). `undefined` until `loadDetailIndex` has finished.
 */
let known: Set<string> | undefined;
let loading: Promise<void> | null = null;

export function loadDetailIndex(): Promise<void> {
  loading ??= idbKeys("details").then(
    (keys) => {
      known = new Set([...keys, ...(known ?? [])]);
    },
    (error: unknown) => {
      loading = null;
      throw error;
    },
  );
  return loading;
}

/** Whether a detail is stored for the card: `undefined` while the index is not loaded (read the store to know). */
export function hasStoredDetail(accountId: string, projectId: string, cardId: string): boolean | undefined {
  return known?.has(keyOf(accountId, projectId, cardId));
}

/** A direct visit has the card key, so it only needs to know whether this account and project have any saved detail. */
export async function hasProjectDetails(accountId: string, projectId: string): Promise<boolean> {
  const keys = await idbKeys("details");
  return keys.some((key) => key.startsWith(`${accountId}:`) && key.endsWith(`:${projectId}`));
}

export async function readDetail(accountId: string, projectId: string, cardId: string): Promise<StoredDetail | null> {
  const key = keyOf(accountId, projectId, cardId);
  const openedAt = Date.now();
  const stored = await idbGet<StoredDetail>("details", key);
  // A concurrent refresh may have replaced the body, or a write may have removed it.
  if (stored) void idbUpdate<StoredDetail>("details", key, (current) => current && ({
    ...current,
    lastOpenedAt: Math.max(openedAt, current.lastOpenedAt ?? current.readAt),
  })).catch(() => undefined);
  return stored ?? null;
}

export async function writeDetail(accountId: string, projectId: string, detail: CardDetail, role: Role, now = Date.now(), openedAt = now, isCurrent = () => true, sharingVersion?: number): Promise<void> {
  if (isRefused(projectId) || !isCurrent() || detail.visibility?.level === "redacted") return;
  const key = keyOf(accountId, projectId, detail.id);
  known?.add(key);
  await idbUpdate<StoredDetail>("details", key, (current) => isCurrent() && !isRefused(projectId) ? {
    detail,
    role,
    sharingVersion,
    readAt: now,
    lastOpenedAt: Math.max(openedAt, current?.lastOpenedAt ?? current?.readAt ?? 0),
  } : undefined);
  await idbTrim("details", (key) => key.endsWith(`:${projectId}`), DETAILS_PER_PROJECT, (record) => {
    const stored = record as StoredDetail | undefined;
    return stored?.lastOpenedAt ?? stored?.readAt ?? 0;
  });
}

/** The card is gone or no longer readable: its copy goes. */
export function forgetDetail(accountId: string, projectId: string, cardId: string): Promise<void> {
  const key = keyOf(accountId, projectId, cardId);
  known?.delete(key);
  return idbDeleteWhere("details", (k) => k === key);
}
