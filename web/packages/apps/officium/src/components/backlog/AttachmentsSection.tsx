"use client";

import { Paperclip } from "lucide-react";
import { Text } from "@javadaba/ui";

import { useReadOnly, useWritePermission } from "../../lib/backlog/read-only-context";
import type { BacklogRepository } from "../../lib/backlog/repository";
import type { Attachment, CardDetail } from "../../lib/backlog/types";
import { AttachmentRow } from "./AttachmentRow";
import { useAttachmentIntake } from "./use-attachment-intake";

/**
 * A card's attachments, kept by Officium (JAVA-3090). A reviewer pastes a screenshot of what was built
 * next to the design it follows; the server reduces an image to the lightest file an AI can still read,
 * so an agent reading the card sees it too. Files are picked, dropped here, or pasted while the card is open.
 */
export function AttachmentsSection({
  projectId,
  repository,
  detail,
  onChanged,
}: {
  projectId: string;
  repository: BacklogRepository;
  detail: CardDetail;
  onChanged: (next: CardDetail) => void | Promise<void>;
}) {
  const readOnly = useReadOnly();
  const canWrite = useWritePermission();
  const intake = useAttachmentIntake({
    enabled: !readOnly,
    send: async (file, onProgress) => {
      if (!canWrite.current) return;
      await onChanged(await repository.uploadAttachment(projectId, detail.id, file, onProgress));
    },
  });

  async function open(file: Attachment) {
    intake.setError(null);
    try {
      const url = URL.createObjectURL(await repository.openAttachment(projectId, detail.id, file));
      const link = document.createElement("a");
      link.href = url;
      link.download = file.name;
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 60_000);
    } catch (err) {
      intake.setError(err instanceof Error ? err.message : "Couldn't fetch that file.");
    }
  }

  async function remove(attachmentId: string) {
    if (!canWrite.current) return;
    await onChanged(await repository.deleteAttachment(projectId, detail.id, attachmentId));
  }

  return (
    <section
      aria-label="Attachments"
      {...intake.dropZone}
      className={`flex flex-col gap-3 rounded-[var(--radius-jd-md)] ${intake.dragging ? "outline-dashed outline-2 outline-offset-4 outline-[color:var(--jd-ink)]/40" : ""}`}
    >
      <h3 className="flex flex-row items-center justify-between gap-2 border-b border-[color:var(--jd-line)] pb-2 text-sm font-bold uppercase tracking-wide">
        <span className="flex flex-row items-center gap-2">
          <Paperclip size={16} /> Attachments
        </span>
        {!readOnly && (
          <label className="cursor-pointer text-xs font-semibold normal-case tracking-normal underline underline-offset-4">
            <Text>Add a file</Text>
            <input
              type="file"
              multiple
              className="sr-only"
              disabled={intake.progress !== null}
              onChange={(e) => {
                void intake.take([...(e.target.files ?? [])]);
                e.target.value = "";
              }}
            />
          </label>
        )}
      </h3>

      {intake.progress && (
        <div className="flex flex-row items-center gap-2 text-xs text-[color:var(--jd-muted)]" role="status">
          <span className="min-w-0 truncate">{intake.progress.label}</span>
          <span className="h-1.5 flex-1 overflow-hidden rounded-[var(--radius-jd-pill)] bg-[color:var(--jd-ink)]/[0.08]">
            <span className="block h-full bg-[color:var(--jd-ink)]/50" style={{ width: `${intake.progress.percent}%`, transitionProperty: "none" }} />
          </span>
          <Text>{intake.progress.percent}%</Text>
        </div>
      )}
      {intake.error && (
        <p role="alert" className="text-xs font-bold text-destructive">
          {intake.error}
        </p>
      )}

      {detail.attachments.length > 0 ? (
        <ul className="flex flex-col gap-2">
          {detail.attachments.map((file) => (
            <AttachmentRow
              key={file.id}
              file={file}
              url={repository.attachmentUrl(projectId, detail.id, file)}
              busy={intake.progress !== null}
              canRemove={!readOnly}
              onOpen={() => void open(file)}
              onRemove={() => void remove(file.id)}
            />
          ))}
        </ul>
      ) : (
        <p className="text-sm font-medium italic text-[color:var(--jd-muted)]">
          {readOnly ? "No attachments." : "No attachments. Paste a screenshot, drop a file here, or add one."}
        </p>
      )}
    </section>
  );
}
