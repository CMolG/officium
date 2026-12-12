import { isApproval, landingStatus } from "./quality-lineage";
import type { Card, CardDetail, Status } from "./types";

/** A card as the board lists it: no description or plan. */
export type ListedCard = Omit<Card, "description" | "actionPlan">;

/** The strip's queue: a person's own look is owed on a card an agent built and finished into Review (card://JAVA-2398).
 *  An epic is no work to review, and a card the person put aside with Later stays out of this pass. */
export function awaitingLook(cards: readonly ListedCard[], later: ReadonlySet<string>): ListedCard[] {
  return cards
    .filter((c) => c.status === "review" && c.executor === "ai" && c.category !== "epic" && !later.has(c.id))
    .sort((a, b) => Date.parse(a.updatedAt) - Date.parse(b.updatedAt) || a.id.localeCompare(b.id));
}

/** Where Approve lands: Deploy, or Done for a spike. The same target a drop from the card's column takes. */
export function approvalTarget(card: Pick<Card, "category">): Status {
  const to = landingStatus("review", "deploy", card.category);
  return to !== null && isApproval("review", to, card.category) ? to : "deploy";
}

/** What the strip shows about the work. Each fact is absent when the card's records hold no source for it. */
export interface FinishFacts {
  madeBy: string | null;
  checks: string | null;
}

const GATE = /^[ \t]*(?:\*\*)?Gate:(?:\*\*)?(.*)$/im;

/** Who made it and what its checks said, from the newest comment an agent wrote on the card (its finishing comment).
 *  Files and lines changed are not here: no record of the card carries them, so the strip never shows them. */
export function finishFacts(card: Pick<CardDetail, "comments">): FinishFacts {
  const mine = [...card.comments].reverse().find((c) => c.author.kind === "agent");
  if (!mine) return { madeBy: null, checks: null };
  const gate = GATE.exec(mine.text)?.[1]?.trim() || null;
  return { madeBy: mine.author.agentName ?? mine.author.name, checks: gate };
}

/** "So far today": the approvals and send-backs this person gave since local midnight, from the cards' review outcomes. */
export function tallyToday(cards: readonly ListedCard[], accountId: string, now: Date): { approved: number; sentBack: number } {
  const midnight = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const mine = cards.flatMap((c) => c.reviewOutcomes ?? []).filter((o) => {
    const at = Date.parse(o.at);
    return o.by.accountId === accountId && at >= midnight && at <= now.getTime();
  });
  return {
    approved: mine.filter((o) => o.verdict === "approved").length,
    sentBack: mine.filter((o) => o.verdict === "sent_back").length,
  };
}
