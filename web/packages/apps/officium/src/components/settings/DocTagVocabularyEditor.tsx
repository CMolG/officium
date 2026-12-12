"use client";

import { Button, Input, Text } from "@javadaba/ui";
import { X } from "lucide-react";
import { useState } from "react";

import { parseTags, vocabularyProblem } from "../../lib/docs/tag-vocabulary";

/** The tags agents may use on a page: typed in (commas add several), removed with a chip; each change saves at once. */
export function DocTagVocabularyEditor({
  tags,
  isOwner,
  saving,
  onChange,
}: {
  tags: string[];
  isOwner: boolean;
  saving: boolean;
  onChange: (next: string[]) => void;
}) {
  const [input, setInput] = useState("");
  const [problem, setProblem] = useState<string | null>(null);

  function add() {
    const next = [...tags, ...parseTags(input)];
    const refused = vocabularyProblem(next);
    setProblem(refused);
    if (refused) return;
    setInput("");
    onChange(next);
  }

  return (
    <div className="flex flex-col gap-3" data-testid="doc-tag-vocabulary">
      {tags.length === 0 ? (
        <Text as="p" className="text-sm text-[color:var(--jd-muted)]">
          No tags declared: agents may use any tag.
        </Text>
      ) : (
        <ul className="flex flex-row flex-wrap gap-2" aria-label="Declared tags">
          {tags.map((tag) => (
            <li key={tag} className="flex flex-row items-center gap-1 rounded-full border border-[color:var(--jd-line)] py-1 pl-3 pr-1 text-sm">
              <Text>{tag}</Text>
              {isOwner && (
                <Button
                  type="button"
                  register="ui"
                  variant="ghost"
                  className="min-h-11 min-w-11 p-0"
                  aria-label={`Remove ${tag}`}
                  disabled={saving}
                  onClick={() => onChange(tags.filter((other) => other !== tag))}
                >
                  <X size={14} aria-hidden="true" />
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}
      {isOwner && (
        <div className="flex flex-row flex-wrap items-end gap-2">
          <label className="flex min-w-0 flex-col gap-1.5">
            <Text className="text-xs font-bold uppercase text-[color:var(--jd-muted)]">Tag</Text>
            <Input
              value={input}
              placeholder="api, how-to"
              className="w-56 max-w-full"
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => e.key === "Enter" && input.trim() !== "" && add()}
            />
          </label>
          <Button type="button" register="ui" className="min-h-11" disabled={saving || input.trim() === ""} onClick={add}>
            Add
          </Button>
        </div>
      )}
      {problem && (
        <Text as="p" role="alert" className="text-sm font-medium text-destructive">
          {problem}
        </Text>
      )}
    </div>
  );
}
