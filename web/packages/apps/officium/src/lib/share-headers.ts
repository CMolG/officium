/** JAVA-807: a shared page's HTML is for whoever holds the link, never for a search engine, a cache or a referrer. */
export const SHARE_PAGE_HEADERS = [
  { key: "X-Robots-Tag", value: "noindex, nofollow" },
  { key: "Cache-Control", value: "no-store" },
  { key: "Referrer-Policy", value: "no-referrer" },
];

export const SHARE_PAGE_SOURCE = "/s/:token*";
