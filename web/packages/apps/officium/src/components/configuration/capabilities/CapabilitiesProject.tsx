"use client";
import { useState } from "react";
import { Button, Note, Text } from "@javadaba/ui";
import { OLLAMA_MANIFEST } from "../../../lib/configuration/capability-draft";
import type { ProjectCapability } from "../../../lib/configuration/project-capabilities";
import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import { useCopy } from "../../../lib/i18n/use-copy";
import { ConfigLoading } from "../ConfigLoading";
import { ConfigPage } from "../ConfigPage";
import { CapabilityEditor } from "./CapabilityEditor";
import { CapabilityList } from "./CapabilityList";
import { useProjectCapabilities } from "./use-project-capabilities";

export function CapabilitiesProject({ projectId }: { projectId: string }) {
  const { project, error: projectError } = useProjectOwner(projectId);
  const { items, setItems, error, retry } = useProjectCapabilities(projectId);
  const [draft, setDraft] = useState<{
    manifest: Record<string, unknown>;
    editing: boolean;
  } | null>(null);
  const [saved, setSaved] = useState<ProjectCapability | null>(null);
  const canWrite =
    project?.id === projectId &&
    (project.role === "owner" || project.role === "editor");
  const resolved = project?.id === projectId;
  const { configuration } = useCopy();
  return (
    <ConfigPage
      title={configuration.sections.capabilities}
      lede="Register the capabilities available to this project and inspect their saved manifests."
    >
      <Text className="text-sm text-[color:var(--jd-muted)]">
        Owners and editors can register and edit project entries. Viewers can
        inspect both sources. Catalog entries are managed by Fluxor.
      </Text>
      {(error || projectError) && (
        <Note tone="danger" role="alert">
          <Text>
            {error || projectError} Retry loading or choose a project you can
            access.
          </Text>
        </Note>
      )}
      {error && (
        <Button
          register="ui"
          variant="outline"
          className="min-h-11 max-w-full self-start whitespace-normal"
          onClick={retry}
        >
          <Text>Retry loading capabilities</Text>
        </Button>
      )}
      {!items && !error && <ConfigLoading label="Loading capabilities" />}
      {!resolved && !projectError && (
        <Text role="status">Checking project permissions…</Text>
      )}
      {saved && (
        <Note tone="success" role="status">
          <Text>
            Saved {saved.id} · Revision {saved.revision}
          </Text>
        </Note>
      )}
      {items && (
        <>
          {canWrite && !draft && (
            <Button
              register="ui"
              className="min-h-11 self-start"
              onClick={() => {
                setSaved(null);
                setDraft({ manifest: OLLAMA_MANIFEST, editing: false });
              }}
            >
              <Text>New capability</Text>
            </Button>
          )}
          {!canWrite && resolved && (
            <Note tone="neutral">
              <Text>
                You have read-only access. Only owners and editors can save
                capabilities.
              </Text>
            </Note>
          )}
          {canWrite && draft && (
            <CapabilityEditor
              projectId={projectId}
              original={draft.manifest}
              editing={draft.editing}
              onCancel={() => setDraft(null)}
              onSaved={(entry) => {
                setItems(
                  [...items.filter((item) => item.id !== entry.id), entry].sort(
                    (a, b) => a.id.localeCompare(b.id),
                  ),
                );
                setSaved(entry);
                setDraft(null);
              }}
            />
          )}
          <CapabilityList
            items={items}
            canWrite={canWrite && !draft}
            onEdit={(entry) => {
              setSaved(null);
              setDraft({ manifest: entry.manifest, editing: true });
            }}
          />
        </>
      )}
    </ConfigPage>
  );
}
