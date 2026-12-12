"use client";

import { useState } from "react";

import { Button, Text } from "@javadaba/ui";

import { useReadOnly, useWritePermission } from "../../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../../lib/backlog/repository";
import type { CardDetail } from "../../../lib/backlog/types";
import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import type { OnChanged } from "./types";

/**
 * The owner's switch on a security card (card://JAVA-871): its text is restricted to the owner and editors until
 * it is completed. Lifting it opens the card to every viewer now, so it asks first; restoring it needs no question.
 * Nobody else sees the switch: the server refuses anyone but the owner.
 */
export function RestrictionBlock({ projectId, repository, detail, onChanged }: { projectId: string; repository: BacklogRepository; detail: CardDetail; onChanged: OnChanged }) {
  const readOnly = useReadOnly();
  const canWrite = useWritePermission();
  const { isOwner } = useProjectOwner(projectId, repository);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (readOnly || !isOwner || detail.category !== "security" || !detail.visibility) return null;
  const restricted = detail.visibility.level !== "open";

  async function set(next: boolean) {
    if (!canWrite.current) return;
    setError(null);
    try {
      const result = await repository.setCardRestriction(projectId, detail.key, next);
      setConfirming(false);
      await onChanged({ ...detail, visibility: result.visibility });
    } catch (err) {
      setError(err instanceof Error && err.message ? err.message : "Couldn't change the restriction. Nothing was changed.");
    }
  }

  return (
    <div data-testid="card-restriction">
      <h3 className="mb-2 text-xs font-bold uppercase text-[color:var(--jd-muted)]">Restriction</h3>
      <div className="flex flex-col gap-2">
        <Text as="p" className="text-sm">
          {restricted ? "Restricted until completed: viewers see a placeholder." : "Open: every viewer can read it."}
        </Text>
        {restricted && !confirming && (
          <Button variant="secondary" onClick={() => setConfirming(true)}>
            Lift the restriction
          </Button>
        )}
        {restricted && confirming && (
          <div className="flex flex-col gap-2" role="group" aria-label="Confirm lifting the restriction">
            <Text as="p" className="text-sm">
              Every viewer of this project will read this card now.
            </Text>
            <div className="flex flex-row flex-wrap gap-2">
              <Button onClick={() => void set(false)}>Lift it</Button>
              <Button variant="secondary" onClick={() => setConfirming(false)}>
                Keep it restricted
              </Button>
            </div>
          </div>
        )}
        {!restricted && (
          <Button variant="secondary" onClick={() => void set(true)}>
            Restrict it again
          </Button>
        )}
        {error && (
          <Text as="p" role="alert" className="text-sm text-[color:var(--jd-danger)]">
            {error}
          </Text>
        )}
      </div>
    </div>
  );
}