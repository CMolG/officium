"use client";

import type { ReactNode } from "react";

import { Text } from "@javadaba/ui";

import type { CardEpic } from "../../lib/backlog/card-epic";

const CLASS = "flex min-h-11 max-w-full flex-row items-center gap-2 text-xs sm:min-h-0";

/**
 * The epic a card belongs to, above its status line. An epic that is a card opens it (`render` wraps the link the page or
 * the dialog opens with); free text an agent wrote names no card, so it is only read.
 */
export function EpicLink({ epic, render }: { epic: CardEpic; render: (children: ReactNode) => ReactNode }) {
  if (epic.kind === "text") {
    return (
      <span data-testid="card-header-epic" className={`${CLASS} text-[color:var(--jd-muted)]`}>
        <Text>Epic: {epic.text}</Text>
      </span>
    );
  }
  return render(
    <span data-testid="card-header-epic" className={`${CLASS} underline underline-offset-4`}>
      <span className="shrink-0 font-[family-name:var(--font-jd-kicker)] uppercase tracking-widest">{epic.key}</span>
      <span className="truncate">{epic.title}</span>
    </span>,
  );
}
