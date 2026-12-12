"use client";

import { prefersReducedMotion } from "@javadaba/sdk/platform";
import { useEffect, useState } from "react";

import { cn } from "../lib/cn";

/*
 * ChapterRail -- the list of a page's sections, with the one in view marked (Web-Product 3.06, JAVA-2404).
 * Pressing a chapter jumps to it (smoothly, never under reduced motion). On a phone the rail is one row
 * that names the chapter in view and opens the list, the way the board draws it; from `md` up it is
 * always open. The sections are found by `id`, so the page keeps its own markup.
 */

export interface Chapter {
  /** The `id` of the section element. */
  id: string;
  label: string;
}

/** The id of the last chapter whose top has passed the line a little under the page's top. */
export function activeChapterOf(tops: ReadonlyMap<string, number>, ids: readonly string[], line = 120): string | null {
  let active: string | null = null;
  for (const id of ids) {
    const top = tops.get(id);
    if (top !== undefined && top <= line) active = id;
  }
  return active ?? ids[0] ?? null;
}

function useActiveChapter(ids: readonly string[]): string | null {
  const [active, setActive] = useState<string | null>(ids[0] ?? null);

  useEffect(() => {
    const read = () => {
      const tops = new Map<string, number>();
      for (const id of ids) {
        const node = document.getElementById(id);
        if (node) tops.set(id, node.getBoundingClientRect().top);
      }
      setActive(activeChapterOf(tops, ids));
    };
    read();
    window.addEventListener("scroll", read, { passive: true });
    return () => window.removeEventListener("scroll", read);
    // The ids are the dependency, not the array: the caller rebuilds it on every render.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ids.join("|")]);

  return active;
}

export function ChapterRail({ label, chapters, className }: { label: string; chapters: readonly Chapter[]; className?: string }) {
  const ids = chapters.map((c) => c.id);
  const active = useActiveChapter(ids);
  const current = chapters.find((c) => c.id === active) ?? chapters[0];
  const [open, setOpen] = useState(false);

  const jump = (id: string) => (e: React.MouseEvent<HTMLAnchorElement>) => {
    const node = document.getElementById(id);
    if (!node) return;
    e.preventDefault();
    node.scrollIntoView({ behavior: prefersReducedMotion() ? "auto" : "smooth", block: "start" });
    history.replaceState(null, "", `#${id}`);
    setOpen(false);
  };

  return (
    <nav aria-label={label} data-jd-component="ChapterRail" className={cn("flex flex-col", className)}>
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen((o) => !o)}
        className="flex min-h-11 cursor-pointer flex-row items-center justify-between gap-2 border-0 bg-transparent p-0 text-left text-sm font-semibold text-[color:var(--jd-ink)] md:hidden"
      >
        {current?.label}
        <span aria-hidden="true" className="text-[color:var(--jd-muted)]">
          {open ? "▴" : "▾"}
        </span>
      </button>
      <ul className={cn("m-0 list-none flex-col gap-0.5 p-0 max-md:pb-2 md:flex-row md:flex-wrap md:flex", open ? "flex" : "hidden")}>
        {chapters.map((c) => (
          <li key={c.id}>
            <a
              href={`#${c.id}`}
              onClick={jump(c.id)}
              aria-current={c.id === active ? "location" : undefined}
              className={cn(
                "flex min-h-11 flex-row items-center rounded-[var(--radius-jd-md)] px-3 text-sm no-underline md:min-h-9",
                c.id === active
                  ? "bg-[color:var(--jd-card)] font-semibold text-[color:var(--jd-ink)]"
                  : "text-[color:var(--jd-muted)] hover:text-[color:var(--jd-ink)]",
              )}
            >
              {c.label}
            </a>
          </li>
        ))}
      </ul>
    </nav>
  );
}
