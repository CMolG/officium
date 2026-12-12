"use client";
import { Button, Note, Text } from "@javadaba/ui";
import type { ProjectCapability } from "../../../lib/configuration/project-capabilities";
import { useCapabilityEditor } from "./use-capability-editor";
import { ManifestFields } from "./ManifestFields";

export function CapabilityEditor({
  projectId,
  original,
  editing,
  onSaved,
  onCancel,
}: {
  projectId: string;
  original: Record<string, unknown>;
  editing: boolean;
  onSaved: (entry: ProjectCapability) => void;
  onCancel: () => void;
}) {
  const { draft, setDraft, extra, setExtra, errors, message, saving, save } =
    useCapabilityEditor(projectId, original, editing, onSaved);
  return (
    <form
      className="flex min-w-0 flex-col gap-6"
      aria-label={editing ? "Edit capability" : "New capability"}
      onSubmit={(event) => {
        event.preventDefault();
        void save();
      }}
    >
      <Text as="h2" className="font-bold">
        {editing ? `Edit ${String(original.id)}` : "Register a capability"}
      </Text>
      <Text as="p" className="text-sm text-[color:var(--jd-muted)]">
        Arrays and nested values use JSON. Invocation text is stored as data and
        is never executed here.
      </Text>
      {editing && (
        <Text className="text-sm">The ID stays fixed during revision.</Text>
      )}
      {message && (
        <Note tone="danger" role="alert">
          <Text>{message}</Text>
        </Note>
      )}
      <ManifestFields
        draft={draft}
        setDraft={setDraft}
        extra={extra}
        setExtra={setExtra}
        errors={errors}
        saving={saving}
        editing={editing}
      />
      <div className="flex flex-row flex-wrap gap-3">
        <Button
          register="ui"
          type="submit"
          className="min-h-11"
          disabled={saving}
        >
          <Text>{saving ? "Saving capability…" : "Save capability"}</Text>
        </Button>
        <Button
          register="ui"
          type="button"
          variant="outline"
          className="min-h-11"
          disabled={saving}
          onClick={onCancel}
        >
          <Text>Cancel</Text>
        </Button>
      </div>
      {saving && (
        <Text role="status">
          Saving capability. Editing is paused until the request finishes.
        </Text>
      )}
    </form>
  );
}
