import type { ValueFigures } from "../../lib/backlog/value-types";
import { formatFigure, formatMoney, hasAgentUsage, labelOf } from "../../lib/backlog/value-format";

/** What the month's figures rest on: the imputed cards, the unattended hours, the prices left out (card://JAVA-1047). */
export function ValueFacts({ current, month }: { current: ValueFigures; month: string }) {
  const period = `${month} (UTC)`;
  return (
    <div className="flex flex-col gap-1 text-sm">
      <p>
        {current.delivered} {current.delivered === 1 ? "card" : "cards"} delivered
        {current.imputed > 0 ? `, ${current.imputed} with imputed hours (their category's mean)` : ""}.
      </p>
      {!hasAgentUsage(current) ? (
        <p className="text-[color:var(--jd-muted)]">{`No agent sessions ran in ${period}.`}</p>
      ) : current.classifiedHours === 0 ? (
        <p className="text-[color:var(--jd-muted)]">{`No agent sessions reported attendance in ${period}.`}</p>
      ) : (
        <p>{`Agents ran unattended for ${current.unattendedHours} of the ${current.classifiedHours} hours with attendance data in ${period}.`}</p>
      )}
      {current.byProvider.length > 1
        ? current.byProvider.map((p) => (
            <p key={p.provider}>
              {labelOf(p.provider)}: {formatFigure.format(p.hours)} agent hours, {formatMoney.format(p.apiValue)} API
              value,{" "}
              {p.fee > 0
                ? `${formatMoney.format(p.fee)} fee${p.costPerDeliveredCard === null ? "" : `, ${formatMoney.format(p.costPerDeliveredCard)} a delivered card`}`
                : "no price set, so no fee"}
              .
            </p>
          ))
        : null}
      {current.unpricedRows > 0 ? (
        <p className="text-[color:var(--jd-muted)]">
          {current.unpricedRows} usage rows are left out of the value: no price for{" "}
          {current.unpricedModels.join(", ")}.
        </p>
      ) : null}
    </div>
  );
}
