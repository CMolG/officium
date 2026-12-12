import { Lock } from "lucide-react";

import { Text } from "@javadaba/ui";

import type { CardVisibility } from "../../lib/backlog/card-restriction-repository";

/** A security card is restricted until it is done (card://JAVA-871): the lock and the words, never colour alone. */
export function RestrictedMarker({ visibility }: { visibility?: CardVisibility | null }) {
  if (!visibility || visibility.level === "open") return null;
  return (
    <span className="inline-flex flex-row items-center gap-1 rounded-[var(--radius-jd-pill)] bg-[color:var(--jd-warn-bg)] px-2 py-0.5 text-xs font-semibold text-[color:var(--jd-warn)]">
      <Lock size={11} className="shrink-0" aria-hidden="true" />
      <Text as="span" className="text-xs font-semibold">
        {visibility.level === "redacted" ? "Restricted" : "Restricted until completed"}
      </Text>
    </span>
  );
}