import { Badge, Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import { findingHref, regressions, type Sweep } from "../../lib/systema/verdicts";

/** A branch's sweep: a chip (clean or n regressed), the baseline it was compared with, and each regression with its evidence. */
export function VerdictLine({ sweep, systemaBase }: { sweep: Sweep | undefined; systemaBase: string }) {
  const copy = useCopy().systema.verdict;
  if (!sweep)
    return (
      <Text className="text-sm text-[color:var(--jd-muted)]" data-testid="verdict">
        {copy.notSwept}
      </Text>
    );
  const red = regressions(sweep);
  return (
    <div className="flex min-w-0 flex-col gap-1" data-testid="verdict">
      <Badge register="tag" tone={red.length ? "danger" : "success"} fill="subtle" size="xs" icon>
        <Text>{red.length ? copy.regressed(red.length) : copy.clean}</Text>
      </Badge>
      {sweep.baseMoved && sweep.sweepBaseRef && (
        <Text className="text-sm text-[color:var(--jd-muted)]" data-testid="base-moved">
          {copy.baseMoved(sweep.sweepBaseRef.slice(0, 9), (sweep.openedBaseRef ?? "").slice(0, 9))}
        </Text>
      )}
      {red.map((d) => (
        <div key={d.domain} className="min-w-0 text-sm" data-testid="regression">
          <a className="font-semibold underline" href={findingHref(systemaBase, sweep.sweepId, d.domain)}>
            {copy.domainDrop(d.domain, d.baselineScore, d.sweepScore)}
          </a>
          <ul className="m-0 list-none p-0">
            {d.newFindings.map((f) => (
              <li key={f.id} className="break-words [overflow-wrap:anywhere]">
                {f.title}
                {f.evidence ? <span className="text-[color:var(--jd-muted)]"> ({f.evidence})</span> : null}
              </li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}
