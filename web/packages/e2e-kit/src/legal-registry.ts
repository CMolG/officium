/*
 * A stand-in for the legal registry (`/api/legal/v1/current/<textKey>`), which `@javadaba/analytics`
 * reads on mount (JAVA-1418). The app e2e servers rewrite `/api/*` to the shared dev API, and a dev
 * API that predates the registry answers 404: the console logs it and the consent bar falls to its
 * "unavailable" phase (JAVA-2971). Like the account session, the registry is stood in for, never asked.
 *
 * `analytics.consent` is an adopted head at version 1 (what `seedConsentDenied` seeds); every other
 * key is an unpublished head (`revision: 0`), as the registry answers a key nobody adopted. A spec
 * that needs another head registers its own `page.route`: the most recent route runs first.
 *
 * Playwright's `page.route` never sees a request a service worker answers, so an app whose worker
 * forwards `/api` to the network (tributa, web-os) leaked real 404s past this stand-in once the worker
 * took the page (JAVA-2979). The kit's `test` therefore blocks workers by default: `legalRegistryContext`
 * is that option, exported so the guard in `kit.test.ts` opens a context exactly as the kit does.
 * A spec that needs a live worker opts back in with `test.use({ serviceWorkers: "allow" })`.
 */
import type { Page } from "@playwright/test";

/** The context option the stand-in needs: see the header. */
export const legalRegistryContext = { serviceWorkers: "block" } as const;

const CONSENT_KEY = "analytics.consent";

export function legalHead(textKey: string): object {
  if (textKey !== CONSENT_KEY) return { textKey, revision: 0 };
  return {
    textKey,
    revision: 1,
    current: { textKey, version: "1", document: "We use analytics cookies to understand how this site is used." },
    effectiveAt: "2026-01-01T00:00:00Z",
  };
}

export async function fakeLegalRegistry(page: Page): Promise<void> {
  await page.route("**/api/legal/v1/current/**", (route) => {
    const textKey = decodeURIComponent(new URL(route.request().url()).pathname.split("/").pop() ?? "");
    return route.fulfill({ json: legalHead(textKey) });
  });
}
