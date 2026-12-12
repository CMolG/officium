"use client";

import { Download, Paperclip, Trash2 } from "lucide-react";

import type { Attachment } from "../../lib/backlog/types";

const ICON_BUTTON =
  "flex flex-row size-11 shrink-0 items-center justify-center rounded-[var(--radius-jd-sm)] text-[color:var(--jd-muted)] hover:bg-[color:var(--jd-ink)]/[0.06] disabled:cursor-not-allowed disabled:opacity-40";

/** One of a card's files: an image shows itself, any file opens; a machine-era file says where it is. */
export function AttachmentRow({
  file,
  url,
  busy,
  canRemove,
  onOpen,
  onRemove,
}: {
  file: Attachment;
  url: string | null;
  busy: boolean;
  canRemove: boolean;
  onOpen: () => void;
  onRemove: () => void;
}) {
  const image = url !== null && file.contentType.startsWith("image/");
  const kept = file.stored ? (file.storedBytes ?? file.size) : file.size;
  return (
    <li className="flex flex-row items-center gap-3 rounded-[var(--radius-jd-md)] border border-[color:var(--jd-line)] p-3">
      {image ? (
        <a href={url} target="_blank" rel="noopener noreferrer" aria-label={`View ${file.name}`} className="shrink-0">
          {/* eslint-disable-next-line @next/next/no-img-element -- a session-bound API file: next/image's optimizer cannot fetch it */}
          <img src={url} alt="" loading="lazy" className="size-12 rounded-[var(--radius-jd-sm)] border border-[color:var(--jd-line)] object-cover" />
        </a>
      ) : (
        <Paperclip size={16} className="shrink-0" aria-hidden="true" />
      )}
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-bold">{file.name}</p>
        <p className="truncate font-[family-name:var(--font-jd-kicker)] text-xs text-[color:var(--jd-muted)]">
          {kept > 0 ? formatSize(kept) : ""}
          {file.stored && file.width ? ` · ${file.width}×${file.height}` : ""}
          {!file.stored && file.path ? ` · on the project's machine: ${file.path}` : ""}
        </p>
      </div>
      <button
        type="button"
        onClick={onOpen}
        disabled={!file.stored || busy}
        aria-label={`Open ${file.name}`}
        title={file.stored ? undefined : "This file stayed on the project's machine: attach it again"}
        className={`${ICON_BUTTON} hover:text-[color:var(--jd-ink)]`}
      >
        <Download size={14} />
      </button>
      {canRemove && (
        <button type="button" onClick={onRemove} aria-label={`Remove ${file.name}`} className={`${ICON_BUTTON} hover:text-destructive`}>
          <Trash2 size={14} />
        </button>
      )}
    </li>
  );
}

function formatSize(bytes: number): string {
  return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
