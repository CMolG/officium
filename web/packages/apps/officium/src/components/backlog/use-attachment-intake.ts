"use client";

import { useRef, useState, type DragEvent } from "react";

import { usePastedFiles } from "./use-pasted-files";

/**
 * How files reach a card (JAVA-3090): picked, dropped on the section, or pasted anywhere on the page
 * while the card is open. A paste into a field that takes text stays that field's paste. Files go one
 * at a time, so a refusal names the file it refuses.
 */
export function useAttachmentIntake({
  enabled,
  send,
}: {
  enabled: boolean;
  send: (file: File, onProgress: (percent: number) => void) => Promise<void>;
}) {
  const [progress, setProgress] = useState<{ label: string; percent: number } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const busy = useRef(false);

  async function take(files: File[]) {
    if (!enabled || busy.current || files.length === 0) return;
    busy.current = true;
    setError(null);
    try {
      for (const file of files) {
        const label = `Sending ${file.name}`;
        setProgress({ label, percent: 0 });
        await send(file, (percent) => setProgress({ label, percent }));
      }
    } catch (err) {
      // The API's own message (JDB-226 directive: "the API's error messages"), not a generic one.
      setError(err instanceof Error ? err.message : "Couldn't send that file.");
    } finally {
      busy.current = false;
      setProgress(null);
    }
  }

  usePastedFiles(enabled, (files) => void take(files));

  const dropZone = enabled
    ? {
        onDragOver: (event: DragEvent) => {
          if (![...event.dataTransfer.types].includes("Files")) return;
          event.preventDefault();
          setDragging(true);
        },
        onDragLeave: () => setDragging(false),
        onDrop: (event: DragEvent) => {
          event.preventDefault();
          setDragging(false);
          void take([...event.dataTransfer.files]);
        },
      }
    : {};

  return { take, progress, error, setError, dragging, dropZone };
}
