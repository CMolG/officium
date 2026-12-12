import { LoadingRegion, Skeleton } from "@javadaba/ui";
import { useLayoutEffect, useRef } from "react";
import { ArrowRight, Hourglass, UserRound } from "lucide-react";

import type { CardRequest } from "../../lib/backlog/card-requests";
import type { Card } from "../../lib/backlog/types";
import { answerLabel } from "../../lib/backlog/format";
import { MUTED_TILE } from "./card-styles";
import { useOpenRequests } from "./CardRequestsContext";
import { LANE_MIN_HEIGHT, NeedsYouLaneShell as LaneShell } from "./NeedsYouLaneShell";
import { splitNeedsYou } from "./needs-you-split";

export interface NeedsYouItem {
  card: Card;
  projectId: string;
  /** Only shown when this lane spans several projects (the projects home). */
  projectName?: string;
}

/** What the board filters by, handed to the lane so it follows them: non-matches fade (never vanish), `liftKey` changes with every filter. */
export interface NeedsYouFilter {
  liftKey: string | number;
  matchesCard: (card: Card) => boolean;
  matchesRequest: (request: CardRequest) => boolean;
}

/** Matches first, in their order, then the rest marked muted. */
function partition<T>(all: readonly T[], matches: (value: T) => boolean) {
  const rows = all.map((value) => ({ value, muted: !matches(value) }));
  return { rows: [...rows.filter((r) => !r.muted), ...rows.filter((r) => r.muted)], matched: rows.filter((r) => !r.muted).length };
}

const ITEM =
  "flex w-64 shrink-0 cursor-pointer flex-col gap-0.5 rounded-[var(--radius-jd-md)] bg-[color:var(--jd-raised)] px-3 py-2 text-left shadow-[0_0_0_1px_var(--jd-line)] transition-shadow hover:shadow-[0_0_0_1px_var(--jd-control-border)]";

/**
 * Pinned lane of open `human` cards assigned to the current person, each showing what it
 * unblocks (JDB-239 directive), and the requests agents made (Off-Board, "Needs you"). A warm band with a
 * white chip per item: the project (on the home), the key and title, Answer with its question count when
 * the card is a form, and what it unblocks. One presentational component, two callers: `Board` (this
 * project only) and `ProjectsHomeSurface` (every project, `projectName` shown).
 */
export function NeedsYouLane({ items: listed, filter, reserve = false, loading = false, onOpen, onOpenRequest }: { items: NeedsYouItem[]; filter?: NeedsYouFilter; reserve?: boolean; loading?: boolean; onOpen: (item: NeedsYouItem) => void; onOpenRequest?: (request: CardRequest) => void }) {
  const allRequests = useOpenRequests();
  // JAVA-1133: an AI card listed with its open request is a "Waiting for you" chip (the home has no live context);
  // on the board the live context already shows it, so the item is dropped, never doubled.
  const { all, carried, plain } = splitNeedsYou(listed, new Set(allRequests.map((r) => r.cardId)));
  const total = all.length + allRequests.length;
  const list = useRef<HTMLUListElement>(null);
  // A filter that changes brings the matches (now first) back into view.
  useLayoutEffect(() => { list.current?.scrollTo({ left: 0 }); }, [filter?.liftKey]);
  // On a board the lane always keeps its height (JAVA-1632): a skeleton while its answer is unknown, a quiet
  // placeholder when nothing needs the person, so the board never shifts when the answer lands.
  if (reserve && loading && total === 0) return <LaneShell><LoadingRegion loading label="Loading what needs you" className="contents" fallbackClassName="contents" fallback={<Skeleton shape="block" className="h-20 w-64 rounded-[var(--radius-jd-md)]" />} /></LaneShell>;
  if (total === 0) return reserve ? <LaneShell><p className="m-0 text-xs text-[color:var(--jd-muted)]">Nothing needs you right now.</p></LaneShell> : null;
  // The board's filters reach this lane (JAVA-1117): matches first, the rest faded but still there, and the heading
  // says how many match. Muting, not hiding, so a filter never makes something that needs the person disappear.
  const items = partition(plain, (item) => filter?.matchesCard(item.card) ?? true);
  const requests = partition(allRequests, (r) => filter?.matchesRequest(r) ?? true);
  const carriedRows = partition(carried, (item) => filter?.matchesCard(item.card) ?? true);
  const shown = items.matched + requests.matched + carriedRows.matched;

  return (
    <section aria-label="Needs you" className="officium-rise shrink-0 px-4 py-3 sm:px-6">
      <div className={`flex ${reserve ? LANE_MIN_HEIGHT : ""} flex-col gap-2 rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-warn-bg)] px-3 py-2.5`}>
        <h2 className="m-0 flex flex-row items-center gap-1.5 text-sm font-bold text-[color:var(--jd-ink)]">
          <UserRound size={14} aria-hidden="true" /> Needs you · {shown === total ? total : `${shown} of ${total}`}
        </h2>
        {/* Every card is the same box (JAVA-121): a fixed width, the title clamped to two lines
            with both reserved, and the "unblocks" line always present -- an invisible placeholder
            when the card unblocks nothing -- so no content can change a card's height. */}
        {filter && shown === 0 && <p role="status" className="m-0 text-xs text-[color:var(--jd-muted)]">Nothing here matches the filters.</p>}
        <ul ref={list} className="m-0 flex list-none flex-row items-stretch gap-2 overflow-x-auto p-0 pb-1">
          {requests.rows.map(({ value: request, muted }) => (
            <li key={request.id} className="flex shrink-0 flex-row">
              <button type="button" onClick={() => onOpenRequest?.(request)} data-testid="needs-you-request" data-muted={muted || undefined} className={`${ITEM} ${muted ? MUTED_TILE : ""}`}>
                <span className="flex flex-row items-center gap-1 text-xs font-semibold text-[color:var(--jd-warn)]">
                  <Hourglass size={11} aria-hidden="true" className="shrink-0" />
                  Waiting for you
                </span>
                <span className="line-clamp-2 min-h-10 text-sm font-semibold leading-5">
                  {request.cardKey} · {request.action}
                </span>
              </button>
            </li>
          ))}
          {carriedRows.rows.map(({ value: item, muted }) => (
            <li key={`${item.projectId}-${item.card.request?.id}`} className="flex shrink-0 flex-row">
              <button type="button" onClick={() => onOpen(item)} data-testid="needs-you-request" data-muted={muted || undefined} className={`${ITEM} ${muted ? MUTED_TILE : ""}`}>
                {item.projectName && (
                  <span className="truncate text-xs font-medium text-[color:var(--jd-muted)]">{item.projectName}</span>
                )}
                <span className="flex flex-row items-center gap-1 text-xs font-semibold text-[color:var(--jd-warn)]">
                  <Hourglass size={11} aria-hidden="true" className="shrink-0" />
                  Waiting for you
                </span>
                <span className="line-clamp-2 min-h-10 text-sm font-semibold leading-5">
                  {item.card.key} · {item.card.request?.action}
                </span>
              </button>
            </li>
          ))}
          {items.rows.map(({ value: item, muted }) => (
            <li key={`${item.projectId}-${item.card.id}`} className="flex shrink-0 flex-row">
              <button type="button" onClick={() => onOpen(item)} data-theater-target="needs-you-card" data-muted={muted || undefined} className={`${ITEM} ${muted ? MUTED_TILE : ""}`}>
                {item.projectName && (
                  <span className="truncate text-xs font-medium text-[color:var(--jd-muted)]">{item.projectName}</span>
                )}
                <span className="line-clamp-2 min-h-10 text-sm font-semibold leading-5">
                  {item.card.key}: {item.card.title}
                </span>
                <span className="flex h-5 min-w-0 flex-row items-center justify-between gap-2">
                  <span
                    aria-hidden={item.card.blocks.length === 0 || undefined}
                    className={`flex min-w-0 flex-row items-center gap-1 text-xs leading-4 text-[color:var(--jd-muted)] ${item.card.blocks.length === 0 ? "invisible" : ""}`}
                  >
                    <ArrowRight size={11} aria-hidden="true" className="shrink-0" />
                    <span className="truncate">
                      {item.card.blocks.length > 0 ? `unblocks ${item.card.blocks.join(", ")}` : "unblocks nothing"}
                    </span>
                  </span>
                  {item.card.formQuestions ? (
                    <span data-testid="needs-you-answer" className="shrink-0 rounded-[var(--radius-jd-pill)] bg-[color:var(--jd-ink)] px-2 py-0.5 text-xs font-semibold leading-4 text-[color:var(--jd-page)]">
                      {answerLabel(item.card.formQuestions)}
                    </span>
                  ) : null}
                </span>
              </button>
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
