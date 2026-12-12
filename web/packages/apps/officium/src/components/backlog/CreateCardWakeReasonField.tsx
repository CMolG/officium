"use client";

import { Button, Select, Text } from "@javadaba/ui";
import { useLayoutEffect, useRef, type RefObject } from "react";

import { FIELD_SELECT } from "../../lib/field-select";
import type { WakeReasonRead } from "./use-wake-reason-names";

export function CreateCardWakeReasonField({ reasons, value, onChange, onRetry, assigneeField }: {
  reasons: WakeReasonRead;
  value: string | null;
  onChange: (reason: string) => void;
  onRetry: () => void;
  assigneeField: RefObject<HTMLLabelElement | null>;
}) {
  const field = useRef<HTMLDivElement>(null);
  const hadFocus = useRef(false);
  const empty = reasons.state === "ready" && reasons.names.length === 0;

  useLayoutEffect(() => {
    const scope = field.current ?? assigneeField.current;
    if (!scope || !hadFocus.current) return;
    const owner = scope.ownerDocument;
    const active = owner.activeElement;
    if (field.current?.contains(active)) return;
    // Radix may focus the dialog itself when a focused child is removed during the read.
    if (active === owner.body || active === scope.closest('[role="dialog"]')) {
      scope.querySelector<HTMLElement>('button, [role="status"]')?.focus();
    }
    if (empty) hadFocus.current = false;
  }, [assigneeField, empty, reasons.state]);

  if (empty) return null;
  return (
    <div
      ref={field}
      onFocus={() => { hadFocus.current = true; }}
      onBlur={({ currentTarget, relatedTarget }) => {
        if (relatedTarget && relatedTarget !== currentTarget.closest('[role="dialog"]') && !currentTarget.contains(relatedTarget)) {
          hadFocus.current = false;
        }
      }}
    >
      {reasons.state === "loading" && (
        <Text as="p" role="status" tabIndex={-1} className="text-sm text-[color:var(--jd-muted)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[color:var(--jd-focus)]">
          Loading wake reasons…
        </Text>
      )}
      {reasons.state === "error" && (
        <div className="flex flex-col items-start gap-1.5">
          <Text as="p" role="alert" className="text-sm text-destructive">Couldn't load wake reasons. Try again before creating a card for a person.</Text>
          <Button type="button" register="ui" variant="outline" className="min-h-11" onClick={onRetry}>Try again</Button>
        </div>
      )}
      {reasons.state === "ready" && (
        <label className="flex flex-col gap-1.5">
          <Text className="text-xs font-bold uppercase text-[color:var(--jd-muted)]">Why it wakes a person (required)</Text>
          <Select
            aria-label="Wake reason"
            value={value}
            onChange={onChange}
            placeholder="Pick a reason…"
            options={reasons.names.map((name) => ({ value: name, label: name }))}
            touchOptionTargets
            wrapValue
            className={FIELD_SELECT}
          />
        </label>
      )}
    </div>
  );
}
