import { ApiError } from "./backlog/api-error";
import { IS_LOCAL } from "./edition";

/**
 * Routes of features that exist only in Officium Cloud, relative to `/officium/v1/`. Officium Local's server answers each
 * with a 501, so the Local web never sends them. The text is the one in `LocalGateFilter.CLOUD_ONLY`; a spec reads that
 * file and goes red when the two drift.
 */
export const CLOUD_ONLY_SOURCE =
  "summons|sessions|usage|presence|account/subscription|github(/.*)?|changelog/ingest|tests/ingest" +
  "|projects/[^/]+/(members|summons|tests|changelog|integration-gate|github(/.*)?|doc-rooms(/.*)?)" +
  "|projects/[^/]+/cards/[^/]+/(prior-failures|queue)" +
  "|projects/[^/]+/docs/.+/_presence" +
  "|projects/[^/]+/(organization|collaborators)" +
  "|projects/[^/]+/(value|usage)|projects/[^/]+/quality-settings" +
  "|organization(/.*)?|organizations(/.*)?|teams(/.*)?|people|collaborators(/.*)?|invitations(/.*)?";

const CLOUD_ONLY = new RegExp(`^/(${CLOUD_ONLY_SOURCE})(/.*)?$`);

/** Whether a path under `/officium/v1` (`/summons`, `/projects/p1/members`) is Cloud-only. A query string is ignored. */
export function isCloudOnly(path: string): boolean {
  return CLOUD_ONLY.test(path.split("?")[0]);
}

/** In Local, a Cloud-only path throws before any request is made; in Cloud it never does. */
export function assertAvailable(path: string, local: boolean = IS_LOCAL): void {
  if (local && isCloudOnly(path)) {
    throw new ApiError("cloud_only", "This feature is part of Officium Cloud and is not available in Officium Local.", 501);
  }
}
