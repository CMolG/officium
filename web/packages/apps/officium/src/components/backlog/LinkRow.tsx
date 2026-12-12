"use client";

import type { ReactNode } from "react";
import { menuTarget } from "@javadaba/ui/feedback";

import type { BoardCard } from "../../lib/backlog/board-copy";
import type { LinkGroup } from "../../lib/backlog/card-link-edge";
import { STATUS_CONFIG } from "../../lib/backlog/status-config";
import { CARD_LINK_MENU_KIND, linkTargetId } from "./card-link-menu-entries";
import { LinkPeek } from "./LinkPeek";
import { StatusShape } from "./StatusShape";

/**
 * One linked card in the Links section: key chip, title, status. Its menu (Open, Remove link) answers to right click, the
 * context-menu key and a long press through `menuTarget`; the row itself only opens the card.
 */
export function LinkRow({
  group,
  linkKey,
  card,
  detail,
  onOpen,
  testId,
}: {
  group: LinkGroup | "epic";
  linkKey: string;
  /** The card, when the board (or the finished-card fetch) has it yet. */
  card: BoardCard | undefined;
  /** A line under the title, such as why a finished link is still shown. */
  detail?: ReactNode;
  onOpen: (cardId: string) => void;
  testId?: string;
}) {
  return (
    <div className="flex flex-row items-center gap-1">
    <button
      type="button"
      disabled={!card}
      data-testid={testId}
      onClick={() => card && onOpen(card.id)}
      {...menuTarget(CARD_LINK_MENU_KIND, linkTargetId(group, linkKey))}
      className="flex min-w-0 flex-1 flex-row min-h-11 items-center justify-between gap-3 rounded-[var(--radius-jd-md)] border border-[color:var(--jd-line)] p-3 text-left transition-colors hover:border-[color:var(--jd-ink)]/40"
    >
      <span className="flex flex-row min-w-0 items-center gap-3">
        <span className="shrink-0 rounded-[var(--radius-jd-sm)] bg-[color:var(--jd-ink)]/[0.06] px-2 py-1 font-[family-name:var(--font-jd-kicker)] text-xs uppercase tracking-widest">{linkKey}</span>
        <span className="flex min-w-0 flex-col">
          {card && <span className="truncate text-sm font-semibold">{card.title}</span>}
          {detail}
        </span>
      </span>
      {card && <StatusShape status={card.status} className="size-4 shrink-0" title={STATUS_CONFIG[card.status].label} />}
    </button>
    {card && <LinkPeek card={card} onOpen={onOpen} />}
    </div>
  );
}
