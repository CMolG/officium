"use client";

import { Bell, BellOff } from "lucide-react";
import { Button } from "@javadaba/ui";

import type { DocSubscription } from "../../lib/backlog/types";
import { useDocSubscriptions } from "../../lib/docs/use-doc-subscriptions";

/**
 * Watch or stop watching a page (JAVA-814): an edit or a comment on a watched page reaches the inbox as one digest.
 * `aria-pressed` carries the state; sighted people get the icon AND the word.
 */
export function DocSubscribeButton({ path, kind = "page" }: { path: string; kind?: DocSubscription["kind"] }) {
  const { isSubscribed, toggle, failure } = useDocSubscriptions();
  const watching = isSubscribed(path, kind);
  return (
    <>
      {failure && <span className="text-xs text-destructive">{failure}</span>}
      <Button type="button" register="ui" size="sm" variant="outline" aria-pressed={watching} onClick={() => void toggle(path, kind)} data-testid="subscribe-button">
        {watching ? <BellOff size={14} aria-hidden="true" /> : <Bell size={14} aria-hidden="true" />} {watching ? "Watching" : "Watch"}
      </Button>
    </>
  );
}
