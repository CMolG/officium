"use client";

import { useSyncExternalStore } from "react";
import { campaignQuery } from "@javadaba/account";
import { Button } from "@javadaba/ui";

import { BASE_PATH } from "@/lib/site";

/**
 * "Try the demo": a plain `<a>` to `/demo` (a full document load, so the board's backend scope
 * starts clean), carrying the visit's campaign (`ref`, `utm_*`, `xv`) so a launch visitor stays
 * credited when they sign up from the demo. The server HTML has the bare href; the query is added
 * once the page knows its own URL. A plain `<a>` does not get Next's basePath (only `<Link>` and the
 * router do), so `BASE_PATH` is written out, as in `not-found.tsx`; without it production linked `/demo`, a 404.
 */
const subscribeNever = () => () => {};

export function TryDemoLink() {
  const query = useSyncExternalStore(subscribeNever, () => campaignQuery(window.location.search), () => "");
  const href = `${BASE_PATH}/demo${query}`;

  return (
    <Button asChild register="cta" variant="outline" size="md">
      <a href={href}>Try the demo</a>
    </Button>
  );
}
