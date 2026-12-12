"use client";

import { Button } from "@javadaba/ui";

const CHOICES = [
  ["warn", "Warn (save with warnings)"],
  ["refuse", "Refuse (turn the page away)"],
] as const;

/** What happens to an agent's page whose frontmatter is wrong: saved with warnings, or refused. */
export function DocAgentFrontmatterChoice({
  value,
  disabled,
  onChange,
}: {
  value: "warn" | "refuse";
  disabled: boolean;
  onChange: (next: "warn" | "refuse") => void;
}) {
  return (
    <div className="flex flex-row flex-wrap gap-2" role="group" aria-label="Agent frontmatter">
      {CHOICES.map(([mode, label]) => (
        <Button
          key={mode}
          type="button"
          register="ui"
          variant={value === mode ? "solid" : "outline"}
          className="h-auto min-h-11 max-w-full whitespace-normal text-left"
          aria-pressed={value === mode}
          disabled={disabled}
          onClick={() => onChange(mode)}
        >
          {label}
        </Button>
      ))}
    </div>
  );
}
