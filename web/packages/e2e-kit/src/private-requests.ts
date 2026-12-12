/** The public legal head the consent banner reads on mount: `/api/legal/v1/current/<one key>`, nothing after it. */
const PUBLIC_LEGAL_HEAD = /(^|\/)api\/legal\/v1\/current\/[^/]+$/;

/**
 * A call to the API that is not one of two allowances: the ecosystem's own session probe
 * (`/account/v1/`), which answers "who is this" and is how the gate decides, and the public legal
 * head (`/api/legal/v1/current/<key>`), a GET that reads no session and is the same for every visitor.
 * Anything else asked of an anonymous visitor is private data requested before the gate
 * (`runtime_guardrails:auth-or-permission-gap`).
 */
export function isPrivateApiRequest(url: string): boolean {
  const { pathname } = new URL(url);
  return /(^|\/)api\//.test(pathname) && !/\/account\/v1\//.test(pathname) && !PUBLIC_LEGAL_HEAD.test(pathname);
}
