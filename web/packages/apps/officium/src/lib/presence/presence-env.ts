"use client";

/**
 * The web half of what the presence beacon reads from the browser (JAVA-1144): the device's id,
 * its coarse label, the close beat on `pagehide`, and the beats the mock backend records for e2e.
 * Android's twin is `presence-env.native.ts`.
 */

const DEVICE_KEY = "officium.presence.device";

export type RecordedBeat =
  | { kind: "beat"; visible: boolean; focused: boolean; tab: string }
  | { kind: "close"; tab: string };

declare global {
  interface Window {
    /** What the mock backend's beacon "sent": there is no API to receive it. */
    __OFFICIUM_PRESENCE__?: RecordedBeat[];
  }
}

let tabDevice: string | null = null;

/** The dashed 8-4-4-4-12 form the API's `UUID.fromString` accepts. */
const UUID_SHAPE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** `crypto.randomUUID` only exists in secure contexts; a frame on a blank parent is not one. */
function newId(): string {
  if (typeof crypto.randomUUID === "function") return crypto.randomUUID();
  const b = crypto.getRandomValues(new Uint8Array(16));
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  const hex = Array.from(b, (x) => x.toString(16).padStart(2, "0")).join("");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

/** Kept in `localStorage` so a device stays one row across visits; a per-tab id when storage is off. */
export function deviceId(): string {
  try {
    const stored = localStorage.getItem(DEVICE_KEY);
    if (stored && UUID_SHAPE.test(stored)) return stored;
    const fresh = newId();
    localStorage.setItem(DEVICE_KEY, fresh);
    return fresh;
  } catch {
    tabDevice ??= newId();
    return tabDevice;
  }
}

/** A const object, not a module `let`: the compiler reorders a read-and-reassigned module binding. */
const currentTab: { id: string | null } = { id: null };

/** One id per tab (JAVA-1148): two tabs of a browser share a device, never a tab. */
export function tabId(): string {
  currentTab.id ??= newId();
  return currentTab.id;
}

/** A page restored from the back/forward cache closed its tab on `pagehide`; it comes back as a new one. */
export function newTab(): string {
  currentTab.id = newId();
  return currentTab.id;
}

export function onPageShow(listener: () => void): () => void {
  const handler = (event: PageTransitionEvent) => {
    if (event.persisted) listener();
  };
  window.addEventListener("pageshow", handler);
  return () => window.removeEventListener("pageshow", handler);
}

/** Browser and OS family only, never the full user agent. */
export function deviceLabel(): string {
  const data = (navigator as Navigator & { userAgentData?: { platform?: string; brands?: { brand: string }[] } })
    .userAgentData;
  const ua = navigator.userAgent;
  const browser =
    data?.brands?.map((b) => b.brand).find((b) => /chrome|edge|opera|brave/i.test(b) && !/chromium/i.test(b))
    ?? (/Edg\//.test(ua) ? "Edge" : /Firefox\//.test(ua) ? "Firefox" : /Chrome\//.test(ua) ? "Chrome" : /Safari\//.test(ua) ? "Safari" : "Browser");
  const os =
    data?.platform
    ?? (/Windows/.test(ua) ? "Windows" : /Android/.test(ua) ? "Android" : /iPhone|iPad/.test(ua) ? "iOS" : /Mac OS/.test(ua) ? "macOS" : /Linux/.test(ua) ? "Linux" : "");
  return os ? `${browser} on ${os}` : browser;
}

/** `sendBeacon` survives the page going away; a `text/plain` body keeps the request free of a preflight. */
export function sendClose(url: string): void {
  if (!navigator.sendBeacon?.(url, "")) void fetch(url, { method: "POST", credentials: "include", keepalive: true });
}

export function onPageHide(listener: () => void): () => void {
  window.addEventListener("pagehide", listener);
  return () => window.removeEventListener("pagehide", listener);
}

export function recordBeat(beat: RecordedBeat): void {
  (window.__OFFICIUM_PRESENCE__ ??= []).push(beat);
}
