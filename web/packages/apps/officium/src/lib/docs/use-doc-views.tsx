"use client";

import { lazy, Suspense, useState, type ReactNode } from "react";

import type { DocInsightsRepository } from "../backlog/doc-insights-repository";
import type { DocPage } from "../backlog/types";

const DocViewsDialog = lazy(() => import("../../components/docs/DocViewsDialog"));

/**
 * Page views (JAVA-810): `onViews` is what Page options offers (absent for Officium's own pages and unpublished drafts,
 * which the app does not count), `element` is the dialog, loaded only when someone opens it.
 */
export function useDocViews(
  repository: DocInsightsRepository | undefined,
  projectId: string,
  page: DocPage,
): { onViews: (() => void) | undefined; element: ReactNode } {
  const [open, setOpen] = useState(false);
  const countable = repository !== undefined && !page.builtin && page.publishedAt !== null;
  const element =
    open && repository ? (
      <Suspense fallback={null}>
        <DocViewsDialog repository={repository} projectId={projectId} path={page.path} onClose={() => setOpen(false)} />
      </Suspense>
    ) : null;
  return { onViews: countable ? () => setOpen(true) : undefined, element };
}
