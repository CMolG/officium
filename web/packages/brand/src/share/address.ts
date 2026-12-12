/*
 * The design's address for a card (Library 18, "Tags"): `{basePath}/og/{path}.png`, for example
 * `/og/memorandum.png`, with the page's revision as a query so caches refresh when the page changes.
 * No store behind it: each project rewrites that address to the page's own `opengraph-image` route
 * (`shareRewrites` in `rewrite.mjs`), which Next prerenders and revalidates with the page.
 */

export interface ShareAddressInput {
  /** The page's path inside its project, without the basePath: `/`, `/pricing`, `/blog/a-post`. */
  path: string;
  /** The project's basePath (`/officium`), or none. */
  basePath?: string;
  /** The page's revision (a date or a hash); a card changes address when the page does. */
  revision?: string;
}

/** The card's address, relative to the origin: `/officium/og/pricing.png?v=2026-11-20`. */
export function shareAddress({ path, basePath = "", revision }: ShareAddressInput): string {
  const trimmed = path.replace(/^\/+|\/+$/g, "");
  const name = trimmed === "" ? "index" : trimmed;
  const prefix = basePath.replace(/\/+$/, "");
  const query = revision ? `?v=${encodeURIComponent(revision)}` : "";
  return `${prefix}/og/${name}.png${query}`;
}

/** The path inside the project of an absolute page address, so `shareMetadata` needs no second input. */
export function pagePath(url: string, basePath = ""): string {
  const { pathname } = new URL(url);
  const prefix = basePath.replace(/\/+$/, "");
  return prefix && pathname.startsWith(prefix) ? pathname.slice(prefix.length) || "/" : pathname;
}
