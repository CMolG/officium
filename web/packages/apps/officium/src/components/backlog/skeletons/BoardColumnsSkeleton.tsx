import { Skeleton } from "@javadaba/ui";

import { STATUS_ORDER } from "../../../lib/backlog/status-config";
import { COLUMN_WIDTH_LG } from "../Column";

/**
 * The board's columns while the cards load: the loaded board's own section (same name, same padding, same
 * scroller) around the real column's box (`COLUMN_WIDTH_LG`), a header bone and three card bones in each.
 */
export function BoardColumnsSkeleton() {
  return (
    <section aria-label="Backlog board" className="relative min-h-0 flex-1 px-4 py-4 sm:px-6 lg:overflow-x-auto lg:overflow-y-hidden">
      <div className="flex flex-col gap-3 lg:h-full lg:min-w-max lg:flex-row">
        {STATUS_ORDER.map((status) => (
          <div
            key={status}
            className={`flex w-full shrink-0 flex-col gap-3 rounded-[var(--radius-jd-bento-m)] bg-[color:var(--jd-card)] p-2.5 lg:h-full ${COLUMN_WIDTH_LG}`}
          >
            <Skeleton className="h-4 w-24" />
            {[0, 1, 2].map((card) => (
              <Skeleton key={card} shape="block" className="h-20 w-full" />
            ))}
          </div>
        ))}
      </div>
    </section>
  );
}
