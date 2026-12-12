"use client";

// card://JAVA-1385 [temporary]: moved from TaskModal, which React Compiler skips
"use no memo";

import { useEffect, useRef, useState } from "react";

import type { BacklogRepository } from "../../../lib/backlog/repository";
import type { Card, CardDetail } from "../../../lib/backlog/types";

export interface LinkableCardsInput {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  allCards: Omit<Card, "description" | "actionPlan">[];
}

/** At most this many keys go in one `key in (...)` read. */
export const LINKED_KEYS_PER_READ = 100;

/**
 * The linked cards the board does not hold, read in as few requests as their count allows: one
 * `key in (...)` list per {@link LINKED_KEYS_PER_READ} keys. A key that matches nothing (deleted,
 * say) is simply absent, and a read that fails leaves its keys out.
 */
export async function readLinkedCards(repository: BacklogRepository, projectId: string, keys: string[]): Promise<Card[]> {
  const chunks: string[][] = [];
  for (let i = 0; i < keys.length; i += LINKED_KEYS_PER_READ) chunks.push(keys.slice(i, i + LINKED_KEYS_PER_READ));
  const pages = await Promise.all(
    chunks.map((chunk) =>
      repository
        .listCards(projectId, { jql: `key in (${chunk.map((key) => JSON.stringify(key)).join(", ")})`, limit: chunk.length })
        .then((page) => page.items, () => [] as Card[]),
    ),
  );
  return pages.flat();
}

/** The cards a card links to, the board's plus the ones it has to read itself. */
export function useLinkableCards({ projectId, repository, detail, allCards }: LinkableCardsInput) {
  // The board no longer loads Completed (it has no column), so a linked card may be missing from
  // `allCards`, and a card's own page has no board at all: every link is missing there. They are
  // read together (`readLinkedCards`), never one request per link: JAVA-369's 95 links once fired
  // 95 card reads at once and drained the API's connection pool (JAVA-2595). Each key is asked for once.
  const [offBoard, setOffBoard] = useState<Card[]>([]);
  const askedFor = useRef(new Set<string>());
  useEffect(() => {
    const known = new Set([...allCards, ...offBoard].map((c) => c.key));
    // The epic is read by key too (the Epic field stores one), so the card's own page, which has no board, links it instead of naming it.
    const epicKey = detail.category !== "epic" && /^[A-Za-z]+-\d+$/.test(detail.epic?.trim() ?? "") ? detail.epic!.trim().toUpperCase() : null;
    const missing = [...new Set([...detail.blockedBy, ...detail.blocks, ...detail.related, ...detail.relatedBy.map((r) => r.key), ...(epicKey ? [epicKey] : [])])]
      .filter((key) => !known.has(key) && !askedFor.current.has(key));
    if (missing.length === 0) return;
    missing.forEach((key) => askedFor.current.add(key));
    void readLinkedCards(repository, projectId, missing).then((found) => {
      if (found.length) setOffBoard((prev) => [...prev, ...found]);
    });
  }, [allCards, offBoard, detail.category, detail.epic, detail.blockedBy, detail.blocks, detail.related, detail.relatedBy, projectId, repository]);
  const linkable = offBoard.length ? [...allCards, ...offBoard] : allCards;
  return linkable;
}
