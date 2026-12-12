"use client";
import { Button, Note, Text } from "@javadaba/ui";
import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import { ConfigSection } from "../ConfigSection";
import { ConfigLoading } from "../ConfigLoading";
import { CapabilityRuleActions } from "./CapabilityRuleActions";
import { CapabilityRuleEditor } from "./CapabilityRuleEditor";
import { useCapabilityRules } from "./use-capability-rules";

export function CapabilityRulesView({ projectId }: { projectId: string }) {
  const { isOwner } = useProjectOwner(projectId);
  const g = useCapabilityRules(projectId);
  return (
    <ConfigSection
      title="Capability rules"
      hint="Require a successful capability execution before matching cards leave a phase. With no rules, cards move as usual."
    >
      {!g.settings && !g.error && (
        <ConfigLoading label="Loading capability rules" />
      )}
      {g.error && (
        <Note tone="danger" role="alert">
          <Text>{g.error} Your unsaved rules are kept.</Text>
        </Note>
      )}
      {!g.settings && g.error && (
        <Button
          type="button"
          register="ui"
          className="min-h-11 self-start"
          onClick={g.reload}
        >
          <Text>Retry loading rules</Text>
        </Button>
      )}
      {g.settings && (
        <>
          {g.draft.length === 0 && (
            <Text>
              No capability rules.{" "}
              {isOwner
                ? "Add a rule to require an execution."
                : "Only the project owner can add rules."}
            </Text>
          )}
          <div className="flex min-w-0 flex-col gap-4">
            {g.draft.map((rule, index) => (
              <CapabilityRuleEditor
                key={index}
                rule={rule}
                index={index}
                disabled={!isOwner || g.saving}
                onChange={(next) =>
                  g.edit(g.draft.map((r, i) => (i === index ? next : r)))
                }
                onRemove={() => g.remove(index)}
              />
            ))}
          </div>
          {isOwner && g.removed && (
            <Note tone="neutral">
              <Text>Rule removed from this draft.</Text>
              <Button
                type="button"
                register="ui"
                variant="ghost"
                className="min-h-11"
                disabled={g.saving}
                onClick={g.undoRemove}
              >
                <Text>Undo removal</Text>
              </Button>
            </Note>
          )}
          {!isOwner && (
            <Note tone="neutral">
              <Text>Only the project owner can edit capability rules.</Text>
            </Note>
          )}
          {g.conflict && (
            <Note tone="warning" role="alert">
              <Text>
                These rules changed since you loaded them. Your draft is still
                visible. Reload the saved rules before saving.
              </Text>
              <Button
                type="button"
                register="ui"
                variant="ghost"
                className="min-h-11"
                onClick={g.reload}
              >
                <Text>Reload saved rules</Text>
              </Button>
            </Note>
          )}
          {g.saved && (
            <Note tone="success" role="status">
              <Text>Capability rules saved.</Text>
            </Note>
          )}
          {isOwner && <CapabilityRuleActions g={g} />}
        </>
      )}
    </ConfigSection>
  );
}
