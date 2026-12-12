"use client";
import { Button, Input, Select, Text } from "@javadaba/ui";
import type { CapabilityRule } from "../../../lib/configuration/capability-rules";
import { CATEGORY_CONFIG } from "../../../lib/backlog/category-config";
import { SIGNAL_LABEL } from "../../../lib/backlog/role-config";

const phases = ["refine", "action", "ready", "review", "deploy"].map(
  (value) => ({ value, label: value }),
);
export function CapabilityRuleEditor({
  rule,
  index,
  disabled,
  onChange,
  onRemove,
}: {
  rule: CapabilityRule;
  index: number;
  disabled: boolean;
  onChange: (rule: CapabilityRule) => void;
  onRemove: () => void;
}) {
  const id = `capability-rule-${index}`;
  return (
    <fieldset
      disabled={disabled}
      className="flex min-w-0 flex-col gap-3 rounded-lg border border-[color:var(--jd-border)] p-4"
    >
      <legend>
        <Text>Rule {index + 1}</Text>
      </legend>
      <label htmlFor={`${id}-name`} className="flex min-w-0 flex-col gap-2">
        <Text>Rule name</Text>
        <Input
          id={`${id}-name`}
          maxLength={120}
          value={rule.name}
          onChange={(e) => onChange({ ...rule, name: e.target.value })}
        />
      </label>
      <label className="flex min-w-0 flex-col gap-2">
        <Text>Required before leaving</Text>
        <Select
          aria-label={`Phase for rule ${index + 1}`}
          className="min-h-11"
          options={phases}
          value={rule.phase}
          onChange={(phase) => onChange({ ...rule, phase })}
        />
      </label>
      <label className="flex min-w-0 flex-col gap-2">
        <Text>Applies to</Text>
        <Select
          aria-label={`Selector for rule ${index + 1}`}
          className="min-h-11"
          value={
            rule.category
              ? `category:${rule.category}`
              : `signal:${rule.signal}`
          }
          options={[
            ...Object.entries(CATEGORY_CONFIG).map(([v, c]) => ({
              value: `category:${v}`,
              label: c.label,
            })),
            ...Object.entries(SIGNAL_LABEL).map(([v, label]) => ({
              value: `signal:${v}`,
              label,
            })),
          ]}
          onChange={(value) => {
            const [kind, selector] = value.split(":");
            onChange({
              ...rule,
              category: kind === "category" ? selector : null,
              signal: kind === "signal" ? selector : null,
            });
          }}
        />
      </label>
      <label
        htmlFor={`${id}-capability`}
        className="flex min-w-0 flex-col gap-2"
      >
        <Text>Capability key</Text>
        <Input
          id={`${id}-capability`}
          value={rule.capability}
          onChange={(e) => onChange({ ...rule, capability: e.target.value })}
        />
      </label>
      <Button
        type="button"
        variant="ghost"
        register="ui"
        className="min-h-11 self-start"
        onClick={onRemove}
      >
        <Text>Remove rule</Text>
      </Button>
    </fieldset>
  );
}
