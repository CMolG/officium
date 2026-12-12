import { Text } from "@javadaba/ui";
import type { ProjectCapability } from "../../../lib/configuration/project-capabilities";
import { ConfigSection } from "../ConfigSection";
import { CapabilityEntry } from "./CapabilityEntry";

export function CapabilityList({
  items,
  canWrite,
  onEdit,
}: {
  items: ProjectCapability[];
  canWrite: boolean;
  onEdit: (entry: ProjectCapability) => void;
}) {
  return (
    <>
      {(["project", "catalog"] as const).map((source) => (
        <ConfigSection
          key={source}
          title={
            source === "project"
              ? "Project capabilities"
              : "Catalog capabilities"
          }
        >
          {!items.some((item) => item.source === source) && (
            <Text>
              {source === "project"
                ? "No project capabilities yet. Owners and editors can register the first entry."
                : "No catalog capabilities available."}
            </Text>
          )}
          <ul
            className="flex min-w-0 flex-col gap-4"
            aria-label={`${source} capabilities`}
          >
            {items
              .filter((item) => item.source === source)
              .map((entry) => (
                <CapabilityEntry
                  key={entry.id}
                  entry={entry}
                  canWrite={canWrite}
                  onEdit={() => onEdit(entry)}
                />
              ))}
          </ul>
        </ConfigSection>
      ))}
    </>
  );
}
