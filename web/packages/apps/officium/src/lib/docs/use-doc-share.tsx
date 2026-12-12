"use client";

import { lazy, Suspense, useEffect, useState, type ReactNode } from "react";

import type { DocPublicLinkRepository } from "../backlog/doc-public-link-repository";
import type { DocPage } from "../backlog/types";

const DocShareDialog = lazy(() => import("../../components/docs/DocShareDialog"));

/**
 * Sharing a page to the web (JAVA-807): `onShare` is what Page options offers (absent where the person can't share
 * the page: a viewer, a draft, an archived page, Officium's own pages), `element` is the dialog. It loads only when
 * someone shares, so reading a page never pays for it.
 */
export function useDocShare(
  repository: DocPublicLinkRepository | undefined,
  projectId: string,
  page: DocPage,
  canWrite: boolean,
): { onShare: (() => void) | undefined; element: ReactNode; isPublic: boolean } {
  const [open, setOpen] = useState(false);
  const [enabled, setEnabled] = useState(false);
  const shareable = repository !== undefined && canWrite && !page.builtin && page.publishedAt !== null && !page.archivedAt;
  useEffect(() => {
    if (!repository || page.builtin || page.publishedAt === null) return;
    let current = true;
    repository.getDocPublicLink(projectId, page.path).then(
      (link) => current && setEnabled(link.enabled),
      () => current && setEnabled(false),
    );
    return () => {
      current = false;
    };
  }, [repository, projectId, page.path, page.builtin, page.publishedAt]);
  const element =
    open && repository ? (
      <Suspense fallback={null}>
        <DocShareDialog repository={repository} projectId={projectId} path={page.path} onChange={setEnabled} onClose={() => setOpen(false)} />
      </Suspense>
    ) : null;
  return { onShare: shareable ? () => setOpen(true) : undefined, element, isPublic: enabled };
}
