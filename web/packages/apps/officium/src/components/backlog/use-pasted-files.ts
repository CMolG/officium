"use client";

import { useEffect, useRef } from "react";

/**
 * Files pasted anywhere on the page (JAVA-3090: a screenshot onto an open card). A paste into a field that
 * takes text stays that field's paste. The web half: Android has no page-wide paste (`.native.ts`).
 */
export function usePastedFiles(enabled: boolean, take: (files: File[]) => void) {
  const takeRef = useRef(take);
  useEffect(() => {
    takeRef.current = take;
  });

  useEffect(() => {
    if (!enabled) return;
    function onPaste(event: ClipboardEvent) {
      if (isTextField(event.target)) return;
      const files = [...(event.clipboardData?.files ?? [])];
      if (files.length === 0) return;
      event.preventDefault();
      takeRef.current(files.map(named));
    }
    document.addEventListener("paste", onPaste);
    return () => document.removeEventListener("paste", onPaste);
  }, [enabled]);
}

function isTextField(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  return target.isContentEditable || target.tagName === "TEXTAREA"
    || (target.tagName === "INPUT" && (target as HTMLInputElement).type !== "file");
}

/** A pasted screenshot arrives as "image.png": stamp it, so two of them are told apart on the card. */
function named(file: File): File {
  if (!/^image\.(png|jpe?g)$/i.test(file.name)) return file;
  const stamp = new Date().toISOString().slice(0, 19).replace(/[:T]/g, "-");
  return new File([file], `screenshot-${stamp}.${file.name.split(".").pop()}`, { type: file.type });
}
