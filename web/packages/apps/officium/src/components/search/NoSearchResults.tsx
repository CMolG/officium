import { Link } from "@javadaba/ui/navigation";

import { Button } from "@javadaba/ui";

export interface NoSearchResultsProps {
  projectId: string;
  /** `false` when the project has no card at all, so "no match" would be the wrong thing to say. */
  projectHasCards: boolean | null;
  ranJql: string;
  onShowEvery: () => void;
}

/** A search that found nothing: what it means, and the way out (every card, or the board). */
export function NoSearchResults({ projectId, projectHasCards, ranJql, onShowEvery }: NoSearchResultsProps) {
  return (
    <div className="flex flex-col items-center gap-3 rounded-[var(--radius-jd-lg)] border border-dashed border-[color:var(--jd-line)] px-6 py-12 text-center">
      <p className="text-sm font-semibold">{projectHasCards === false ? "This project has no cards yet" : "No cards match this search"}</p>
      {ranJql ? (
        <Button type="button" register="ui" variant="outline" size="sm" onClick={onShowEvery}>
          Show every card
        </Button>
      ) : (
        <Button asChild register="ui" size="sm">
          <Link href={`/app/p/${projectId}`}>Go to the board</Link>
        </Button>
      )}
    </div>
  );
}
