"use client";

import { createContext, useContext, useEffect, useState } from "react";
import { Info } from "lucide-react";

import { Button, Popover, PopoverContent, PopoverTrigger, Text } from "@javadaba/ui";

import type { BoardCard } from "../../lib/backlog/board-copy";
import type { BacklogRepository } from "../../lib/backlog/repository";

/** Sprint names by id, read once by the Links section (card://JAVA-2400); a row outside it knows none. */
const SprintNames = createContext<ReadonlyMap<string, string>>(new Map());
export const SprintNamesProvider = SprintNames.Provider;

export function useSprintNames(projectId: string, repository: BacklogRepository): ReadonlyMap<string, string> {
  const [names, setNames] = useState<ReadonlyMap<string, string>>(new Map());
  useEffect(() => {
    let live = true;
    repository.listSprints(projectId).then((sprints) => live && setNames(new Map(sprints.map((s) => [s.id, s.name]))), () => undefined);
    return () => { live = false; };
  }, [projectId, repository]);
  return names;
}

/** Who works a linked card and in which sprint, with the way to open it: from the row's info button, never only on hover. */
export function LinkPeek({ card, onOpen }: { card: BoardCard; onOpen: (cardId: string) => void }) {
  const names = useContext(SprintNames);
  const [open, setOpen] = useState(false);
  const who = card.assignees.length ? card.assignees.map((a) => a.name).join(", ") : "Nobody yet";
  const sprint = card.sprintId ? (names.get(card.sprintId) ?? "In a sprint") : "Backlog";
  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <button type="button" aria-label={`Who and sprint of ${card.key}`} className="flex flex-row size-11 shrink-0 items-center justify-center rounded-[var(--radius-jd-md)] text-[color:var(--jd-muted)] hover:text-[color:var(--jd-ink)]">
          <Info size={16} aria-hidden="true" />
        </button>
      </PopoverTrigger>
      <PopoverContent className="w-64">
        <div className="flex flex-col gap-2 p-3">
          <div className="flex flex-row gap-2 text-sm">
            <Text className="shrink-0 font-semibold">Who</Text>
            <Text className="min-w-0 wrap-anywhere">{who}</Text>
          </div>
          <div className="flex flex-row gap-2 text-sm">
            <Text className="shrink-0 font-semibold">Sprint</Text>
            <Text className="min-w-0 wrap-anywhere">{sprint}</Text>
          </div>
          <Button type="button" register="ui" size="sm" className="min-h-11" onClick={() => { setOpen(false); onOpen(card.id); }}>Open {card.key}</Button>
        </div>
      </PopoverContent>
    </Popover>
  );
}
