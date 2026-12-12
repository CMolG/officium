"use client";

import { Fragment, useState } from "react";
import { ArrowDown, ArrowUp, ArrowUpDown } from "lucide-react";
import { Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import { ariaSort, COVERAGE_COLUMNS, DEFAULT_SORT, nextSort, sortRows, type Sort } from "../../lib/systema/coverage-columns";
import type { ModuleRow } from "../../lib/systema/coverage-report";
import { MutantList } from "./MutantList";
import { QualityFindings } from "./QualityFindings";

const ARROWS = { ascending: ArrowUp, descending: ArrowDown, none: ArrowUpDown } as const;

/**
 * Every module with a column per figure, sortable through header buttons. The table owns its scroll container and
 * keeps the module column in view, so a narrow phone scrolls the table and never the page.
 */
export function ModuleTable({ rows }: { rows: ModuleRow[] }) {
  const copy = useCopy().systema.coverage.table;
  const [sort, setSort] = useState<Sort>(DEFAULT_SORT);
  const [open, setOpen] = useState<string | null>(null);
  const sorted = sortRows(rows, COVERAGE_COLUMNS, sort);
  return (
    <div className="min-h-0 min-w-0 overflow-x-auto rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)]" data-testid="module-table">
      <table className="w-full border-collapse text-sm">
        <caption className="sr-only">{copy.caption}</caption>
        <thead>
          <tr className="text-left text-xs text-[color:var(--jd-muted)]">
            <th scope="col" className="sticky left-0 bg-[color:var(--jd-page)] p-2 font-medium">
              <Text>{copy.module}</Text>
            </th>
            {COVERAGE_COLUMNS.map((c) => {
              const Arrow = ARROWS[ariaSort(sort, c.id)];
              return (
              <th key={c.id} scope="col" aria-sort={ariaSort(sort, c.id)} className="p-1 font-medium">
                <button type="button" aria-label={copy.sortBy(c.label)} onClick={() => setSort(nextSort(sort, c.id))} className="flex min-h-11 flex-row items-center gap-1 px-1">
                  <Text>{c.label}</Text>
                  <Arrow size={12} aria-hidden="true" />
                </button>
              </th>
              );
            })}
          </tr>
        </thead>
        <tbody>
          {sorted.map((row) => {
            const expanded = open === row.path && (row.mutation !== null || row.quality.length > 0);
            const detail = expanded ? row.mutation : null;
            return (
              <Fragment key={row.path}>
                <tr data-testid="module-row" data-measured={String(row.measured)} className="border-t border-[color:var(--jd-line)]">
                  <th scope="row" className="sticky left-0 bg-[color:var(--jd-page)] p-2 text-left font-medium">
                    {row.mutation || row.quality.length > 0 ? (
                      <button type="button" aria-expanded={expanded} aria-label={row.mutation ? copy.mutation.open(row.path) : copy.quality.open(row.path)} onClick={() => setOpen(expanded ? null : row.path)} className="flex min-h-11 flex-row items-center gap-1 text-left">
                        <Text>{row.path}</Text>
                      </button>
                    ) : (
                      <Text className="block">{row.path}</Text>
                    )}
                    {row.reused && <Text className="block text-xs font-normal text-[color:var(--jd-muted)]">{copy.reused}</Text>}
                    {!row.measured && <Text className="block text-xs font-normal text-[color:var(--jd-muted)]">{copy.reason(row.reason ?? "no report")}</Text>}
                    {row.mutationReason && <Text className="block text-xs font-normal text-[color:var(--jd-muted)]">{copy.mutation.reason(row.mutationReason)}</Text>}
                  </th>
                  {COVERAGE_COLUMNS.map((c) => {
                    const v = c.value(row);
                    return (
                      <td key={c.id} className="p-2 tabular-nums" data-column={c.id} data-source={c.id === "combined" && v !== null ? (row.combinedSource ?? undefined) : undefined}>
                        <Text>{v === null ? (c.empty ?? copy.notMeasured) : c.format(v)}</Text>
                        {c.id === "combined" && v !== null && (row.combinedSource === "unit" || row.combinedSource === "e2e") && (
                          <Text className="block text-xs font-normal text-[color:var(--jd-muted)]">{copy.combinedSource[row.combinedSource]}</Text>
                        )}
                      </td>
                    );
                  })}
                </tr>
                {expanded && (
                  <tr data-testid="mutation-detail-row">
                    <td colSpan={COVERAGE_COLUMNS.length + 1} className="bg-[color:var(--jd-page)]">
                      {detail && <MutantList mutation={detail} />}
                      {row.quality.length > 0 && <QualityFindings findings={row.quality} />}
                    </td>
                  </tr>
                )}
              </Fragment>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
