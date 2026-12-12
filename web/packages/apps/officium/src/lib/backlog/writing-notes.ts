import { projectRequest } from "../configuration/project-api";
import { usesMemoryBackend } from "./backend-scope";

/**
 * `POST /projects/{id}/writing-notes` (card://JAVA-2395): the project's writing checker run on the text a person just
 * saved, so the client holds no second checker. A note never blocks a save: this is asked after it, and a failure
 * here answers no notes.
 */
export interface WritingNote {
  /** The field the note is about: `description`, `actionPlan` or `text` (a comment). */
  field: string;
  rule: string;
  line: number;
  message: string;
}

export async function checkWriting(projectId: string, fields: Record<string, string>): Promise<WritingNote[]> {
  if (Object.keys(fields).length === 0) return [];
  try {
    if (usesMemoryBackend()) {
      const { memoryWritingNotes } = await import("./memory-writing-notes");
      return memoryWritingNotes(projectId, fields);
    }
    const { notes } = await projectRequest<{ notes: WritingNote[] }>(`/projects/${projectId}/writing-notes`, {
      method: "POST",
      body: JSON.stringify({ fields }),
    });
    return notes;
  } catch {
    return [];
  }
}
