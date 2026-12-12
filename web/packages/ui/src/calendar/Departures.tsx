"use client";

import * as React from "react";

import { Button } from "../ui/button";
import { type CalendarItem, departures } from "./calendar-events";
import type { CalendarView } from "./calendar-view";
import { parseCivilKey } from "./calendar-dates";
import { dayKey, startOfDayInstant } from "./calendar-zone";

/*
 * Departures (Lib-Calendar, P35): what leaves next from every app, as a table of When, What, Room and
 * State, in time order. The rows are the account's calendar items; each says which app it came from
 * (`source`, the Room) and where it stands (`state`). The full form is the calendar's third view; with
 * `limit` it is the short list the desktop panel and the account's renewals draw, and "N more" leads to
 * the calendar. It reads items it is handed and fetches nothing.
 */

export type DeparturesProps = CalendarView & {
  items: readonly CalendarItem[];
  now: Date;
  /** Show only the next few and a "N more" link to the calendar. */
  limit?: number;
  onOpen: (item: CalendarItem) => void;
  /** The short form's "N more": opens the calendar on Departures. */
  onSeeAll?: () => void;
};

const CELL = "flex min-w-0 flex-row items-center px-3 text-sm";
const HEAD = "text-[10px] font-bold uppercase tracking-[0.16em] text-[color:var(--jd-faint)]";

function when(item: CalendarItem, view: Pick<CalendarView, "zone" | "formats" | "labels">): string {
  const day = view.formats.dayHeading(startOfDayInstant(parseCivilKey(dayKey(item.startsAt, view.zone)), view.zone));
  return `${day} · ${item.allDay ? view.labels.allDay : view.formats.time(item.startsAt)}`;
}

export function Departures({ items, now, limit, zone, formats, labels, onOpen, onSeeAll }: DeparturesProps) {
  const all = React.useMemo(() => departures(items, now, zone), [items, now, zone]);
  const shown = limit === undefined ? all : all.slice(0, limit);
  const more = all.length - shown.length;
  const view = { zone, formats, labels };

  if (all.length === 0) {
    return (
      <div className="rounded-[var(--radius-jd-xl)] bg-[color:var(--jd-card)] px-6 py-10 text-center">
        <p className="text-sm font-semibold">{labels.departuresEmpty}</p>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-2">
      <div role="table" aria-label={labels.departures} className="flex flex-col">
        <div role="row" className="flex min-h-9 flex-row items-center">
          <span role="columnheader" className={`${CELL} ${HEAD} w-44 shrink-0`}>{labels.departuresWhen}</span>
          <span role="columnheader" className={`${CELL} ${HEAD} flex-1`}>{labels.departuresWhat}</span>
          <span role="columnheader" className={`${CELL} ${HEAD} w-28 shrink-0`}>{labels.departuresRoom}</span>
          <span role="columnheader" className={`${CELL} ${HEAD} w-24 shrink-0`}>{labels.departuresState}</span>
        </div>
        {shown.map((item) => (
          <button
            key={item.id}
            type="button"
            role="row"
            onClick={() => onOpen(item)}
            className="flex min-h-11 w-full flex-row items-center rounded-[var(--radius-jd-md)] text-left text-[color:var(--jd-ink)] hover:bg-[color:var(--jd-card)]"
          >
            <span role="cell" className={`${CELL} w-44 shrink-0 tabular-nums text-[color:var(--jd-muted)]`}>{when(item, view)}</span>
            <span role="cell" className={`${CELL} flex-1 font-semibold`}>{item.title}</span>
            <span role="cell" className={`${CELL} w-28 shrink-0 text-[color:var(--jd-muted)]`}>{item.source ?? labels.yours}</span>
            <span role="cell" className={`${CELL} w-24 shrink-0 text-[color:var(--jd-muted)]`}>{item.state ?? ""}</span>
          </button>
        ))}
      </div>
      {more > 0 && onSeeAll && (
        <Button variant="outline" register="ui" size="sm" className="min-h-11 min-w-11 self-start" onClick={onSeeAll}>
          {labels.moreDepartures(more)}
        </Button>
      )}
    </div>
  );
}
