import type { Metadata } from "next";

import { pagePath, shareAddress } from "./address";
import { SHARE_CONTENT_TYPE, SHARE_SIZE } from "./spec";

/*
 * What the page carries for its card (Library 18, "Tags"): the og: and twitter: tags. The card
 * itself is the colocated `opengraph-image` file, which Next turns into og:image, its width and
 * height, and twitter:image; `shareImage` is what that file exports, and its `alt` (from
 * `shareAlt(spec)`) becomes og:image:alt and twitter:image:alt, so the card is always described.
 *
 * Made when the page is published, in the page's language: og:locale and every word on the card
 * follow the page (Tributa in Spanish, the rest in English).
 *
 * The card's address is the design's `{basePath}/og/{path}.png` (`address.ts`), which each project
 * rewrites to the page's own `opengraph-image` route (`@javadaba/brand/share/rewrite`): no image
 * store, Next prerenders the card and revalidates it with the page. A page in a project that has not
 * added the rewrite leaves `card` unset and keeps the address Next derives.
 */

/** Export these from `opengraph-image.tsx`: `export const { size, contentType } = shareImage;`. */
export const shareImage = { size: SHARE_SIZE, contentType: SHARE_CONTENT_TYPE } as const;

export interface ShareMetadataInput {
  /** The page's own title and first line; the card does not repeat them word for word. */
  title: string;
  description: string;
  /** The page's canonical address, absolute. */
  url: string;
  /** `en_US` for every product except Tributa's `es_ES`. */
  locale?: "en_US" | "es_ES";
  /** `article` for a dish, a post or a guide; `website` for a home. */
  type?: "website" | "article";
  /** Name the card by its `/og/...png` address; the project must have `shareRewrites()`. */
  card?: { basePath?: string; revision?: string };
}

export function shareMetadata({ title, description, url, locale = "en_US", type = "website", card }: ShareMetadataInput): Metadata {
  const image = card && new URL(shareAddress({ path: pagePath(url, card.basePath), ...card }), url).toString();
  return {
    title,
    description,
    openGraph: { type, siteName: "Javadaba", title, description, url, locale, ...(image && { images: [image] }) },
    twitter: { card: "summary_large_image", title, description, ...(image && { images: [image] }) },
  };
}
