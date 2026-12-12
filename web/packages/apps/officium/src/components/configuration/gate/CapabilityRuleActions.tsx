"use client";
import { Button, Text } from "@javadaba/ui";
import type { useCapabilityRules } from "./use-capability-rules";

export function CapabilityRuleActions({
  g,
}: {
  g: ReturnType<typeof useCapabilityRules>;
}) {
  return (
    <>
      {!g.valid && (
        <Text role="alert">
          Give every rule a unique name and a catalog capability key.
        </Text>
      )}
      <div className="flex flex-row flex-wrap gap-3">
        <Button
          type="button"
          register="ui"
          variant="ghost"
          className="min-h-11"
          disabled={g.saving || g.draft.length >= 50}
          onClick={() =>
            g.edit([
              ...g.draft,
              {
                name: "",
                phase: "action",
                category: "feature",
                signal: null,
                capability: "",
              },
            ])
          }
        >
          <Text>Add capability rule</Text>
        </Button>
        <Button
          type="button"
          register="ui"
          variant="ghost"
          className="min-h-11"
          disabled={g.saving || g.unchanged}
          onClick={g.cancel}
        >
          <Text>Discard edits</Text>
        </Button>
        <Button
          type="button"
          register="ui"
          className="min-h-11"
          disabled={g.saving || g.unchanged || !g.valid || g.conflict}
          onClick={() => void g.save()}
        >
          <Text>{g.saving ? "Saving rules…" : "Save capability rules"}</Text>
        </Button>
      </div>
      <Text className="text-sm text-[color:var(--jd-muted)]">
        Add up to 50 rules. Discard edits restores the saved list. Save is
        available after you change valid rules. During a save, wait for the
        result. Reload after a conflict.
      </Text>
    </>
  );
}
