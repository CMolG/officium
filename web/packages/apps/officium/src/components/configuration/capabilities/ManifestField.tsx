import { Label, Text, Textarea } from "@javadaba/ui";
import type { CapabilityError } from "../../../lib/configuration/project-capabilities";

export function ManifestField({
  field,
  value,
  errors,
  locked,
  onChange,
}: {
  field: readonly [string, string, boolean];
  value: string;
  errors: CapabilityError[];
  locked: boolean;
  onChange: (value: string) => void;
}) {
  const [key, label, json] = field;
  const id = `capability-${key}`;
  return (
    <div className="flex min-w-0 flex-col gap-2">
      <Label htmlFor={id}>
        <Text>
          {label}
          {json ? " (JSON)" : ""}
        </Text>
      </Label>
      <Textarea
        id={id}
        value={value}
        rows={json ? 4 : 2}
        readOnly={locked}
        className="min-h-11 w-full min-w-0"
        aria-invalid={errors.length > 0}
        aria-describedby={errors.length ? `${id}-errors` : undefined}
        onChange={(event) => onChange(event.target.value)}
      />
      {errors.length > 0 && (
        <ul
          id={`${id}-errors`}
          className="flex min-w-0 flex-col gap-1"
          role="alert"
        >
          {errors.map((error, index) => (
            <li
              key={index}
              className="break-words text-sm text-[color:var(--jd-danger)]"
            >
              <Text>
                {error.path || "/"}: {error.message}
              </Text>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
