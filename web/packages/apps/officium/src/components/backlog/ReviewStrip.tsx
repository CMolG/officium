"use client";

import { useEffect, useRef, useState } from "react";
import { Check, Clock3, Undo2 } from "lucide-react";

import { useAuthSession } from "@javadaba/account";
import { onKeyDown } from "@javadaba/sdk/platform";
import { Button, Text } from "@javadaba/ui";
import { useDockReserve } from "@javadaba/ui/hooks";

import type { BacklogRepository } from "../../lib/backlog/repository";
import { approvalTarget, awaitingLook, finishFacts, tallyToday, type FinishFacts, type ListedCard } from "../../lib/backlog/review-strip";
import type { Status } from "../../lib/backlog/types";
import type { SendBackRequest } from "./board/use-board-dialogs";

const NO_FACTS: FinishFacts = { madeBy: null, checks: null };

/** The facts of the card in front, read from its records; a read that fails shows none, never a guess. */
function useFacts(projectId: string, repository: BacklogRepository, cardId: string | undefined, updatedAt: string | undefined) {
  const [facts, setFacts] = useState<{ id: string; value: FinishFacts } | null>(null);
  useEffect(() => {
    if (!cardId) return;
    let live = true;
    repository.getCard(projectId, cardId).then((detail) => live && setFacts({ id: cardId, value: finishFacts(detail) }), () => undefined);
    return () => { live = false; };
  }, [projectId, repository, cardId, updatedAt]);
  return facts && facts.id === cardId ? facts.value : NO_FACTS;
}

/** Keys 1, 2 and 3 act on the card in front, unless the person is typing or a dialog holds the focus. */
function useReviewKeys(enabled: boolean, actions: readonly (() => void)[]) {
  useEffect(() => {
    if (!enabled) return;
    return onKeyDown((event) => {
      const busy = (event.target as Element | null)?.closest?.("input, textarea, select, [contenteditable='true'], [role='dialog']");
      const act = actions[["1", "2", "3"].indexOf(event.key)];
      if (busy || event.metaKey || event.ctrlKey || event.altKey || !act) return;
      event.preventDefault();
      act();
    });
  }, [enabled, actions]);
}

export interface ReviewStripProps {
  projectId: string;
  repository: BacklogRepository;
  cards: readonly ListedCard[] | null;
  /** Opens the board's review dialog for the move: the same one a drop from the card's column opens. */
  onDecide: (request: SendBackRequest) => void;
}

/**
 * What an agent finished, one card at a time, with one key each (card://JAVA-2398): 1 Approve, 2 Send back, 3 Later.
 * Approve and Send back open the review dialogs the card's own moves open, so the scorecard and the reasons are
 * never skipped. Later only sets the card aside for this pass.
 */
export function ReviewStrip({ projectId, repository, cards, onDecide }: ReviewStripProps) {
  const accountId = useAuthSession().session?.accountId;
  const [later, setLater] = useState<ReadonlySet<string>>(new Set());
  const queue = awaitingLook(cards ?? [], later);
  const card = queue[0];
  const facts = useFacts(projectId, repository, card?.id, card?.updatedAt);
  const today = accountId && cards ? tallyToday(cards, accountId, new Date()) : null;

  const decide = (to: Status) => card && onDecide({ card, to, position: 0 });
  const actions = [() => decide(card ? approvalTarget(card) : "deploy"), () => decide("todo"), () => card && setLater(new Set([...later, card.id]))];
  useReviewKeys(card !== undefined, actions);
  const dock = useRef<HTMLElement>(null);
  useDockReserve(dock, card !== undefined);

  if (!card) return null;
  return (
    // Below lg: last in the board (`order-last`), sticky at the bottom, on its own surface so the cards behind it do not show through.
    // From lg: the panel is taken out of the notice row's height (the lane sets it), so a pending review never moves the board (JAVA-2866).
    <section ref={dock} aria-label="Finished by an agent" className="shrink-0 px-4 py-2 sm:px-6 max-lg:sticky max-lg:bottom-0 max-lg:z-30 max-lg:order-last max-lg:bg-[color:var(--jd-page)] lg:relative lg:p-0">
      <div className="flex min-w-0 flex-col gap-2 overflow-hidden rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-raised)] px-3 py-2.5 shadow-[0_0_0_1px_var(--jd-line)] lg:absolute lg:inset-x-6 lg:inset-y-3">
        {/* The panel's one scroller on a laptop. Its children never shrink (a squeezed title reads as nothing), and the actions sit
            below it, never over it. The 8 px bottom fade is a declared deviation from ScrollArea's 32 px: the body is ~70 px tall,
            so a longer fade would dim the Made by line, and no fade leaves a hard sliver of the next line. */}
        <div className="flex min-w-0 flex-col gap-2 lg:min-h-0 lg:flex-1 lg:gap-1 lg:overflow-y-auto lg:pb-2 lg:[mask-image:linear-gradient(to_top,transparent,#000_8px)]">
          <h2 className="m-0 text-sm font-bold text-[color:var(--jd-ink)] lg:shrink-0">Finished by an agent · {queue.length} left</h2>
          <Text data-testid="review-title" className="block line-clamp-2 min-w-0 text-sm font-semibold [overflow-wrap:anywhere] lg:line-clamp-1 lg:shrink-0" title={`${card.key}: ${card.title}`}>{card.key}: {card.title}</Text>
          <ul className="m-0 flex min-w-0 list-none flex-col gap-0.5 p-0 [overflow-wrap:anywhere] text-xs text-[color:var(--jd-muted)] lg:shrink-0">
            {facts.madeBy && <li className="min-w-0 [overflow-wrap:anywhere]"><Text className="block line-clamp-1" title={`Made by ${facts.madeBy}`}>Made by {facts.madeBy}</Text></li>}
            {facts.checks && <li className="min-w-0 [overflow-wrap:anywhere]"><Text className="block line-clamp-2" title={`Checks: ${facts.checks}`}>Checks: {facts.checks}</Text></li>}
          </ul>
          {today && today.approved + today.sentBack > 0 && (
            <p role="status" className="m-0 text-xs text-[color:var(--jd-muted)] lg:shrink-0">So far today: {today.approved} approved, {today.sentBack} sent back</p>
          )}
        </div>
        {/* One row from lg: icons and key hints leave between lg and xl, where the three labels are all the width allows (the keys still work). */}
        <div className="flex flex-row flex-wrap items-center gap-2 lg:shrink-0 lg:flex-nowrap">
          <Button type="button" register="ui" size="sm" onClick={actions[0]} aria-keyshortcuts="1"><Check size={14} aria-hidden="true" className="lg:max-xl:hidden" /> Approve <kbd className="lg:max-xl:hidden">1</kbd></Button>
          <Button type="button" register="ui" size="sm" variant="secondary" onClick={actions[1]} aria-keyshortcuts="2"><Undo2 size={14} aria-hidden="true" className="lg:max-xl:hidden" /> Send back <kbd className="lg:max-xl:hidden">2</kbd></Button>
          <Button type="button" register="ui" size="sm" variant="ghost" onClick={actions[2]} aria-keyshortcuts="3"><Clock3 size={14} aria-hidden="true" className="lg:max-xl:hidden" /> Later <kbd className="lg:max-xl:hidden">3</kbd></Button>
        </div>
      </div>
    </section>
  );
}
