import { percent, type ModuleRow } from "./coverage-report";

/**
 * The module table's columns, as data: a sibling card (duplication, end-to-end) adds a column by adding an
 * entry here. `value` is null when the module was not measured for that column, and null always sorts last.
 */
export type Column = {
  id: string;
  label: string;
  value: (row: ModuleRow) => number | null;
  format: (value: number) => string;
  sortable: boolean;
  /** What a missing value shows instead of "Not measured" (a side the card did not measure: a dash). */
  empty?: string;
};

const pct = (value: number) => `${value}%`;
const count = (value: number) => String(value);

/** Technical debt as hours and minutes ("1h 30min"), the way SonarQube writes it. */
export const minutes = (value: number) => (value < 60 ? `${value}min` : `${Math.floor(value / 60)}h${value % 60 ? ` ${value % 60}min` : ""}`);

export const COVERAGE_COLUMNS: Column[] = [
  { id: "line", label: "Unit", value: (r) => (r.measured ? percent(r.lines) : null), format: pct, sortable: true },
  { id: "e2e", label: "E2E", value: (r) => percent(r.e2e), format: pct, sortable: true, empty: "–" },
  { id: "combined", label: "Combined", value: (r) => percent(r.combined), format: pct, sortable: true, empty: "–" },
  { id: "branch", label: "Branch", value: (r) => (r.measured ? percent(r.branches) : null), format: pct, sortable: true },
  { id: "mutation", label: "Mutation", value: (r) => r.mutation?.score ?? null, format: pct, sortable: true },
  { id: "ratchet", label: "Ratchet debt", value: (r) => r.ratchet, format: count, sortable: true },
  { id: "dead", label: "Dead exports", value: (r) => r.deadExports, format: count, sortable: true },
  { id: "duplication", label: "Duplication", value: (r) => (r.duplication && r.duplication.totalLines > 0 ? Math.round((1000 * r.duplication.duplicatedLines) / r.duplication.totalLines) / 10 : null), format: pct, sortable: true },
  { id: "complexity", label: "Complex functions", value: (r) => r.complexFunctions, format: count, sortable: true },
  { id: "debt", label: "Debt", value: (r) => r.debtMinutes, format: minutes, sortable: true },
];

export type Sort = { id: string; dir: "asc" | "desc" };

/** The default: line coverage, lowest first. */
export const DEFAULT_SORT: Sort = { id: "line", dir: "asc" };

/** What a header press does: a new column starts ascending, the same column flips. */
export function nextSort(current: Sort, id: string): Sort {
  return current.id === id ? { id, dir: current.dir === "asc" ? "desc" : "asc" } : { id, dir: "asc" };
}

/** The rows by a column; a row without a value is last in both directions, ties by path. */
export function sortRows(rows: ModuleRow[], columns: Column[], sort: Sort): ModuleRow[] {
  const column = columns.find((c) => c.id === sort.id) ?? columns[0];
  const sign = sort.dir === "asc" ? 1 : -1;
  return [...rows].sort((a, b) => {
    const [x, y] = [column.value(a), column.value(b)];
    if (x === null || y === null) return x === y ? a.path.localeCompare(b.path) : x === null ? 1 : -1;
    return x === y ? a.path.localeCompare(b.path) : sign * (x - y);
  });
}

/** `aria-sort` of a header. */
export function ariaSort(sort: Sort, id: string): "ascending" | "descending" | "none" {
  return sort.id !== id ? "none" : sort.dir === "asc" ? "ascending" : "descending";
}
