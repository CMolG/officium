import { Button, Text } from "@javadaba/ui";
import type { ProjectCapability } from "../../../lib/configuration/project-capabilities";

export function CapabilityEntry({
  entry,
  canWrite,
  onEdit,
}: {
  entry: ProjectCapability;
  canWrite: boolean;
  onEdit: () => void;
}) {
  return (
    <li className="flex min-w-0 flex-col gap-3 rounded-2xl bg-[color:var(--jd-card)] p-4">
      <div className="flex min-w-0 flex-row flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 flex-col gap-1">
          <Text as="h3" className="break-words font-bold">
            {entry.id}
          </Text>
          <Text className="text-sm text-[color:var(--jd-muted)]">
            {entry.source === "catalog" ? "Catalog" : "Project"} · Revision{" "}
            {entry.revision}
          </Text>
        </div>
        {canWrite && entry.source === "project" && (
          <Button
            register="ui"
            variant="outline"
            className="min-h-11 max-w-full whitespace-normal"
            onClick={onEdit}
          >
            <Text className="min-w-0 break-words">Edit {entry.id}</Text>
          </Button>
        )}
      </div>
      <details className="min-w-0">
        <summary className="min-h-11 cursor-pointer py-3">
          <Text>Stored manifest for {entry.id}</Text>
        </summary>
        <pre className="whitespace-pre-wrap break-words text-xs">
          {JSON.stringify(entry.manifest, null, 2)}
        </pre>
      </details>
    </li>
  );
}
