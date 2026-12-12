/** The only image a shared page draws: the server rewrites a page's own file references to its public files route, and nothing else may call out. */
const PUBLIC_FILE = /^https?:\/\/[^/?#]+(?:\/[^?#]*)?\/officium\/v1\/public\/docs\/[^/?#]+\/files\/[^/?#]+$/;

export function resolvePublicImage(src: string): string | null {
  return PUBLIC_FILE.test(src) ? src : null;
}
