import { Note, Text } from "@javadaba/ui";
import {
  MANIFEST_FIELDS,
  OPTIONAL_FIELDS,
  fieldFor,
} from "../../../lib/configuration/capability-draft";
import type { CapabilityError } from "../../../lib/configuration/project-capabilities";
import { ManifestField } from "./ManifestField";

export function ManifestFields({
  draft,
  setDraft,
  extra,
  setExtra,
  errors,
  saving,
  editing,
}: {
  draft: Record<string, string>;
  setDraft: (value: Record<string, string>) => void;
  extra: string;
  setExtra: (value: string) => void;
  errors: CapabilityError[];
  saving: boolean;
  editing: boolean;
}) {
  const unplaced = errors.filter((error) => !fieldFor(error.path));
  return (
    <>
      {errors.length > 0 && (
        <Note tone="danger" role="alert">
          <Text>Correct the highlighted fields, then save again.</Text>
          <ul className="flex min-w-0 flex-col gap-1">
            {errors.map((error, index) => (
              <li key={index} className="min-w-0 break-words">
                <a
                  className="inline-flex flex-row min-h-11 min-w-0 items-center underline"
                  href={`#capability-${fieldFor(error.path) ?? "additional"}`}
                >
                  <Text className="min-w-0 break-words">
                    Correct {error.path || "/"}
                  </Text>
                </a>
              </li>
            ))}
          </ul>
        </Note>
      )}
      {MANIFEST_FIELDS.map((field) => (
        <ManifestField
          key={field[0]}
          field={field}
          value={draft[field[0]]}
          errors={errors.filter((error) => fieldFor(error.path) === field[0])}
          locked={saving || (editing && field[0] === "id")}
          onChange={(value) => setDraft({ ...draft, [field[0]]: value })}
        />
      ))}
      <details
        open={
          errors.some((error) =>
            OPTIONAL_FIELDS.some(([key]) => key === fieldFor(error.path)),
          ) || unplaced.length > 0
            ? true
            : undefined
        }
      >
        <summary className="min-h-11 cursor-pointer py-3">
          <Text>Optional fields and additional properties</Text>
        </summary>
        <div className="flex min-w-0 flex-col gap-4 py-3">
          <Text className="text-sm text-[color:var(--jd-muted)]">
            Leave optional fields empty to omit them. Remove unknown properties
            in Additional properties.
          </Text>
          {OPTIONAL_FIELDS.map((field) => (
            <ManifestField
              key={field[0]}
              field={field}
              value={draft[field[0]]}
              errors={errors.filter(
                (error) => fieldFor(error.path) === field[0],
              )}
              locked={saving}
              onChange={(value) => setDraft({ ...draft, [field[0]]: value })}
            />
          ))}
          <ManifestField
            field={["additional", "Additional properties", true]}
            value={extra}
            errors={unplaced}
            locked={saving}
            onChange={setExtra}
          />
        </div>
      </details>
    </>
  );
}
