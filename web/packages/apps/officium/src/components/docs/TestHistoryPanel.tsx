"use client";

import { useEffect, useState } from "react";
import { Button } from "@javadaba/ui";
import { Timer } from "lucide-react";

import type { BacklogRepository } from "../../lib/backlog/repository";
import { formatDate } from "../../lib/backlog/format";
import type { SuiteTrend, TestRun } from "../../lib/backlog/test-history-types";
import { SuiteRow } from "./SuiteRow";

const messageOf = (err: unknown) => (err instanceof Error ? err.message : "Couldn't reach the Officium API.");

/**
 * The test-run history (JAVA-766, officium-api.md §8.12): every full run the project's runner
 * posted, and per suite whether it is getting slower. A suite is flagged only against its own recent
 * median, with a floor in seconds, so the machine's noise never reads as a regression.
 *
 * Read-only: runs come from `scripts/local-tests.mjs` with the pipeline token, never from here.
 */
export function TestHistoryPanel({ projectId, repository }: { projectId: string; repository: BacklogRepository }) {
  const [suites, setSuites] = useState<SuiteTrend[] | null>(null);
  const [runs, setRuns] = useState<TestRun[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [tick, setTick] = useState(0);
  const [tier, setTier] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    Promise.all([repository.listTestSuites(projectId), repository.listTestRuns(projectId, { limit: 5 })]).then(
      ([nextSuites, nextRuns]) => {
        if (cancelled) return;
        setSuites(nextSuites);
        setRuns(nextRuns);
        setError(null);
      },
      (err) => !cancelled && setError(messageOf(err)),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, repository, attempt, tick]);

  useEffect(
    () =>
      repository.subscribe(projectId, (event) => {
        if (event.type === "tests.changed" || event.type === "stream.ready") setTick((n) => n + 1);
      }),
    [projectId, repository],
  );

  const tiers = [...new Set((suites ?? []).flatMap((suite) => (suite.tier ? [suite.tier] : [])))].sort();
  const shown = suites?.filter((suite) => tier === null || suite.tier === tier) ?? [];
  const overBudget = shown.filter((suite) => suite.growing && suite.rule === "budget").length;
  const slower = shown.filter((suite) => suite.growing && suite.rule !== "budget").length;

  return (
    <section aria-labelledby="test-history-heading" className="flex flex-col gap-4">
      <div className="flex min-w-0 flex-col gap-1">
        <h2 id="test-history-heading" className="text-xl font-bold">
          Test history
        </h2>
        <p className="max-w-prose text-sm text-[color:var(--jd-muted)]">
          How long each test suite takes, run after run, so a suite that slowly gets slower shows up before it
          costs everyone minutes. A suite is flagged when its latest passing run is clearly above its own recent
          median, or over its budget when it has one.
        </p>
      </div>

      {suites === null || runs === null ? (
        error ? (
          <div role="alert" className="flex flex-col items-start gap-3 rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-bad-bg)] p-6">
            <p className="text-sm font-semibold">Couldn&apos;t load the test history</p>
            <p className="text-sm text-[color:var(--jd-muted)]">{error}</p>
            <Button type="button" register="ui" variant="outline" size="sm" onClick={() => setAttempt((n) => n + 1)}>
              <span>Try again</span>
            </Button>
          </div>
        ) : (
          <p role="status" className="text-sm text-[color:var(--jd-muted)]">
            Loading the test history…
          </p>
        )
      ) : runs.length === 0 ? (
        <div
          data-testid="test-history-empty"
          className="flex flex-col items-start gap-3 rounded-[var(--radius-jd-lg)] border border-dashed border-[color:var(--jd-line)] p-6"
        >
          <Timer size={22} className="text-[color:var(--jd-muted)]" aria-hidden="true" />
          <p className="text-base font-semibold">No test runs yet</p>
          <p className="max-w-prose text-sm text-[color:var(--jd-muted)]">
            Runs arrive on their own once the project&apos;s test runner has the pipeline token: the owner connects
            it under Changelog, and every full run of the suites is recorded here.
          </p>
        </div>
      ) : (
        <>
          <p role="status" className="text-sm font-medium" data-testid="test-history-summary">
            {overBudget + slower === 0
              ? `No suite is getting slower. Last run ${formatDate(runs[0].startedAt)} on ${runs[0].machine || "an unnamed machine"}, ${runs[0].failed === 0 ? "all passing" : `${runs[0].failed} failing`}.`
              : [
                  overBudget > 0 && `${overBudget} ${overBudget === 1 ? "suite is" : "suites are"} over budget.`,
                  slower > 0 && `${slower} ${slower === 1 ? "suite is" : "suites are"} getting slower.`,
                ]
                  .filter(Boolean)
                  .join(" ")}
          </p>
          {tiers.length > 0 && (
            <div role="group" aria-label="Filter by tier" className="flex flex-row flex-wrap gap-2">
              {[null, ...tiers].map((name) => (
                <Button
                  key={name ?? "all"}
                  type="button"
                  register="ui"
                  variant={tier === name ? "solid" : "outline"}
                  size="sm"
                  aria-pressed={tier === name}
                  onClick={() => setTier(name)}
                >
                  <span>{name ?? "All tiers"}</span>
                </Button>
              ))}
            </div>
          )}
          <ul className="flex flex-col gap-3" aria-label="Suites">
            {shown.map((suite) => (
              <SuiteRow key={suite.suite} trend={suite} />
            ))}
          </ul>
        </>
      )}
    </section>
  );
}
