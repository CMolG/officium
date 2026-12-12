import type { ReactNode } from "react";

import { Button } from "@javadaba/ui";
import { Link } from "@javadaba/ui/navigation";
import { ArrowLeft } from "lucide-react";

/** The card page's top bar: the way back to the board and, once the card is read, its epic beside it (JAVA-2081). */
export function CardPageNav({ boardHref, epic }: { boardHref: string; epic?: ReactNode }) {
  return (
    <nav aria-label="Card page" className="flex shrink-0 flex-row flex-wrap items-center gap-x-4 border-b border-[color:var(--jd-line)] px-3 py-1">
      <Button asChild register="ui" variant="ghost" className="min-h-11">
        <Link href={boardHref}>
          <ArrowLeft size={16} aria-hidden="true" /> Back to the board
        </Link>
      </Button>
      {epic}
    </nav>
  );
}
