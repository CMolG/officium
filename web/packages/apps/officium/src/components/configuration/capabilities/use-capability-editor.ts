"use client";
import { useRef, useState } from "react";
import { ApiError } from "../../../lib/backlog/api-error";
import {
  ALL_FIELDS,
  draftFrom,
  parseDraft,
} from "../../../lib/configuration/capability-draft";
import { messageOf } from "../../../lib/configuration/project-api";
import {
  saveProjectCapability,
  type CapabilityError,
  type ProjectCapability,
} from "../../../lib/configuration/project-capabilities";

export function useCapabilityEditor(
  projectId: string,
  original: Record<string, unknown>,
  editing: boolean,
  onSaved: (entry: ProjectCapability) => void,
) {
  const [draft, setDraft] = useState(() => draftFrom(original));
  const [extra, setExtra] = useState(() =>
    JSON.stringify(
      Object.fromEntries(
        Object.entries(original).filter(
          ([key]) => !ALL_FIELDS.some(([known]) => known === key),
        ),
      ),
      null,
      2,
    ),
  );
  const [errors, setErrors] = useState<CapabilityError[]>([]);
  const [message, setMessage] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const pending = useRef(false);
  async function save() {
    if (pending.current) return;
    const parsed = parseDraft(
      draft,
      Object.fromEntries(
        Object.entries(original).filter(([key]) =>
          ALL_FIELDS.some(([known]) => known === key),
        ),
      ),
    );
    let additional: unknown;
    try {
      additional = JSON.parse(extra);
    } catch {
      parsed.errors.push({
        path: "",
        message: "Enter valid JSON in Additional properties.",
      });
    }
    if (
      !additional ||
      typeof additional !== "object" ||
      Array.isArray(additional)
    ) {
      parsed.errors.push({
        path: "",
        message: "Additional properties must be a JSON object.",
      });
    }
    if (parsed.errors.length) {
      setErrors(parsed.errors);
      return;
    }
    const manifest = {
      ...(additional as Record<string, unknown>),
      ...parsed.manifest,
    };
    // card://JAVA-2886: revision edits can never create a second identity, including through extra JSON.
    if (editing) manifest.id = original.id;
    pending.current = true;
    setSaving(true);
    setMessage(null);
    setErrors([]);
    try {
      onSaved(await saveProjectCapability(projectId, manifest));
    } catch (error) {
      const body =
        error instanceof ApiError
          ? (error.body as { errors?: CapabilityError[] } | null)
          : null;
      setErrors(
        error instanceof ApiError &&
          error.code === "catalog_capability_protected"
          ? [
              {
                path: "/id",
                message: editing
                  ? "The catalog now owns this ID. Cancel this revision and register a new capability with a different ID."
                  : "This ID belongs to the catalog. Choose a different ID for your project entry.",
              },
            ]
          : (body?.errors ?? []),
      );
      setMessage(
        `${messageOf(error)} Your draft is kept. Correct the fields or check your connection, then save again.`,
      );
    } finally {
      pending.current = false;
      setSaving(false);
    }
  }
  return { draft, setDraft, extra, setExtra, errors, message, saving, save };
}
