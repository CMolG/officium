"use client";

import { useEffect, useState } from "react";
import { Button } from "@javadaba/ui";

import type { DocInsights, DocInsightsRepository } from "../../lib/backlog/doc-insights-repository";

type DocInsightsPanelProps = {
  repository: DocInsightsRepository;
  projectId: string;
  path: string;
};

type Shown = { key: string; insights: DocInsights } | { key: string; failed: true } | null;

const plural = (count: number, word: string) => `${count.toLocaleString("en-US")} ${word}${count === 1 ? "" : "s"}`;

/**
 * How often the app opened a page over the last 30 days (JAVA-810): anonymous counts, never names. Each state says
 * what it is in words: loading, a project too small to show figures without pointing at a person, a page nobody
 * opened, a failed read with a retry, and the figures with the day they start from.
 */
export function DocInsightsPanel({ repository, projectId, path }: DocInsightsPanelProps) {
  const [shown, setShown] = useState<Shown>(null);
  const [attempt, setAttempt] = useState(0);
  const key = `${projectId}/${path}/${attempt}`;

  useEffect(() => {
    let current = true;
    repository.getDocInsights(projectId, path).then(
      (insights) => current && setShown({ key, insights }),
      () => current && setShown({ key, failed: true }),
    );
    return () => {
      current = false;
    };
  }, [repository, projectId, path, key]);

  const state = shown?.key === key ? shown : null;
  if (!state) {
    return (
      <p className="text-sm text-[color:var(--jd-muted)]" role="status" data-testid="doc-insights-loading">
        Loading page views…
      </p>
    );
  }
  if ("failed" in state) {
    return (
      <div className="flex flex-col items-start gap-2" role="alert" data-testid="doc-insights-error">
        <p className="text-sm">Couldn&apos;t load the page views. The page itself is fine.</p>
        <Button type="button" register="ui" size="sm" variant="outline" className="min-h-11" onClick={() => setAttempt(attempt + 1)}>
          Try again
        </Button>
      </div>
    );
  }
  const { insights } = state;
  if (!insights.available || insights.views === null || insights.readers === null) {
    return (
      <p className="text-sm text-[color:var(--jd-muted)]" data-testid="doc-insights-small">
        Page views show in projects with three or more members, so nobody can work out who read what.
      </p>
    );
  }
  if (insights.views === 0) {
    return (
      <p className="text-sm" data-testid="doc-insights-empty">
        Nobody opened this page in the last 30 days.
        {insights.countingSince && <span className="text-[color:var(--jd-muted)]"> Counting since {insights.countingSince}.</span>}
      </p>
    );
  }
  const peak = Math.max(1, ...insights.days.map((day) => day.views));
  return (
    <section className="flex flex-col gap-2" aria-label="Page views" data-testid="doc-insights">
      <p className="text-sm">
        <span data-testid="doc-insights-total">
          {plural(insights.views, "view")} · {plural(insights.readers, "reader")}
        </span>{" "}
        <span className="text-[color:var(--jd-muted)]">
          in the last 30 days ({insights.from} to {insights.to})
        </span>
        {insights.countingSince && (
          <span className="text-[color:var(--jd-muted)]" data-testid="doc-insights-since">
            {" "}
            · counting since {insights.countingSince}
          </span>
        )}
      </p>
      <ol className="flex h-16 flex-row items-end gap-px" aria-label="Views per day">
        {insights.days.map((day) => (
          <li
            key={day.day}
            title={`${day.day}: ${plural(day.views, "view")}`}
            className="min-h-px flex-1 rounded-sm bg-[color:var(--jd-muted)]"
            style={{ height: `${Math.max(day.views === 0 ? 3 : 12, (day.views / peak) * 100)}%`, opacity: day.views === 0 ? 0.25 : 1 }}
          />
        ))}
      </ol>
    </section>
  );
}
