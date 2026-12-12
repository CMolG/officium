"use client";

import { Button } from "@javadaba/ui";
import { Link } from "@javadaba/ui/navigation";
import { Sparkles, ThumbsDown, ThumbsUp } from "lucide-react";

import { docsPath } from "../../lib/backlog/search-links";
import type { AnswerState } from "../../lib/docs/use-doc-answer";

const BOX = "flex flex-col items-start gap-3 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-4 sm:p-6";

/**
 * The answer to an Ask (JAVA-812), every state in words: asking, the answer with the pages it cites and a
 * Helpful / Not helpful vote, no answer (not counted), the free plan, the monthly cap with its reset date,
 * and the provider being down (retryable).
 */
export function DocAnswerPanel(props: { projectId: string; state: AnswerState; onVote: (helpful: boolean) => void; onRetry: () => void }) {
  const { projectId, state, onVote, onRetry } = props;
  if (state.phase === "idle") return null;
  return (
    <section className={BOX} aria-label="Answer" aria-live="polite" data-testid="doc-answer">
      <h3 className="flex flex-row items-center gap-2 text-sm font-semibold">
        <Sparkles size={16} aria-hidden="true" /> Answer from this project&apos;s published pages
      </h3>
      {state.phase === "asking" && <p role="status" className="text-sm text-[color:var(--jd-muted)]">Reading the pages…</p>}
      {state.phase === "answered" && state.answer.noAnswer && (
        <p className="text-sm" data-testid="doc-answer-none">
          No answer in this project&apos;s pages
        </p>
      )}
      {state.phase === "answered" && !state.answer.noAnswer && (
        <>
          <p className="max-w-prose text-sm" data-testid="doc-answer-text">
            {state.answer.answer}
          </p>
          <ul className="flex flex-col gap-1" aria-label="Pages cited">
            {state.answer.citations.map((page) => (
              <li key={page.path} className="text-sm">
                <Link href={docsPath(projectId, page.path)} className="underline" data-testid="doc-answer-citation">
                  {page.title}
                </Link>
              </li>
            ))}
          </ul>
          <div className="flex flex-row flex-wrap items-center gap-2" role="group" aria-label="Was this helpful?">
            <Button type="button" register="ui" variant="outline" size="sm" aria-pressed={state.vote === true} onClick={() => onVote(true)}>
              <ThumbsUp size={14} aria-hidden="true" /> Helpful
            </Button>
            <Button type="button" register="ui" variant="outline" size="sm" aria-pressed={state.vote === false} onClick={() => onVote(false)}>
              <ThumbsDown size={14} aria-hidden="true" /> Not helpful
            </Button>
          </div>
        </>
      )}
      {state.phase === "refused" && (
        <>
          <p className="max-w-prose text-sm" role="alert" data-testid={`doc-answer-${state.kind}`}>
            {state.message}
          </p>
          {state.kind === "unavailable" && (
            <Button type="button" register="ui" variant="outline" size="sm" onClick={onRetry}>
              Try again
            </Button>
          )}
        </>
      )}
    </section>
  );
}
