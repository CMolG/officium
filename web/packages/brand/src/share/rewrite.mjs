/*
 * The rewrites that give every card its `/og/{path}.png` address (`@javadaba/brand/share/rewrite`).
 * Add them in the project's `next.config` `rewrites()`; Next prefixes their source with the project's
 * basePath on its own, so an app under `/officium` answers `/officium/og/...png`:
 *
 *   async rewrites() { return [...shareRewrites(), ...yourRewrites]; }
 *
 * The home has its own rule because `/:path*` cannot be empty before `/opengraph-image`. A page inside
 * a route group has its route named `opengraph-image-<hash>` by Next, which no rule can derive: that page
 * keeps its derived address and is listed as an exception where its project names it.
 */
export function shareRewrites() {
  return [
    { source: "/og/index.png", destination: "/opengraph-image" },
    { source: "/og/:path*.png", destination: "/:path*/opengraph-image" },
  ];
}
