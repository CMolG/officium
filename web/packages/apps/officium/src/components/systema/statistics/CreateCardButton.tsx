"use client";

import { useState } from "react";
import { Button, Text } from "@javadaba/ui";

import { getBacklogRepository } from "../../../lib/backlog/get-repository";
import { useCopy } from "../../../lib/i18n/use-copy";
import type { InsightRow } from "../../../lib/systema/statistics";

type State = "idle" | "creating" | "created" | "failed";

/**
 * Turns an insight into a card tagged `systema`. The client key names the domain and the insight, so pressing it
 * twice, or from two tabs, leaves one card.
 */
export function CreateCardButton({ projectId, domain, insight }: { projectId: string; domain: string; insight: InsightRow }) {
  const copy = useCopy().systema.statistics;
  const [state, setState] = useState<State>("idle");
  const create = () => {
    setState("creating");
    const description = [insight.evidence, insight.path && `Path: ${insight.path}`].filter(Boolean).join("\n\n");
    getBacklogRepository()
      .createCard(projectId, { title: insight.title, description, tags: ["systema"], clientKey: `systema:${domain}:${insight.id}` })
      .then(
        () => setState("created"),
        () => setState("failed"),
      );
  };
  return (
    <span className="flex flex-row items-center gap-2">
      <Button type="button" register="ui" onClick={create} disabled={state === "creating" || state === "created"} className="min-h-11" data-testid="create-card">
        {state === "created" ? copy.cardCreated : copy.createCard}
      </Button>
      {state === "failed" && (
        <Text role="alert" className="text-xs text-[color:var(--jd-bad)]">
          {copy.cardFailed}
        </Text>
      )}
    </span>
  );
}
