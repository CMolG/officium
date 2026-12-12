"use client";

import { useEffect, type RefObject } from "react";

/** The editor's current text, handed to a ref the page's command menu reads (JAVA-808); null again when the editor goes. */
export function useDraftPublisher(target: RefObject<string | null>, body: string): void {
  useEffect(() => {
    target.current = body;
    return () => {
      target.current = null;
    };
  }, [target, body]);
}
