"use client";

import { useEffect } from "react";

import { trackConversion } from "@javadaba/analytics";

import { OFFICIUM_LOCAL } from "@/lib/editions";

/**
 * Records a visit that leaves for the Local repository. One delegated listener, because the footer is a
 * server component and its links take no handler. `trackConversion` is the only analytics export the
 * Local edition's stub carries, and it attaches the visit's campaign.
 */
export function RepoLinkTracker() {
  useEffect(() => {
    const onClick = (event: MouseEvent) => {
      const anchor = (event.target as Element | null)?.closest?.("a");
      if (!anchor || anchor.getAttribute("href") !== OFFICIUM_LOCAL.repoUrl) return;
      trackConversion("officium_local_repo", { placement: anchor.closest("footer") ? "footer" : "pricing" });
    };
    document.addEventListener("click", onClick);
    return () => document.removeEventListener("click", onClick);
  }, []);
  return null;
}
