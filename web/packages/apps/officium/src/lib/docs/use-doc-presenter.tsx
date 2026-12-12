"use client";

import { lazy, Suspense, useState, type ReactNode } from "react";

const DocPresentation = lazy(() => import("../../components/docs/DocPresentation"));

/**
 * A page presented (JAVA-808): `present(body)` opens the full-screen slides of that text, `element` is where
 * they render. The slides load only when someone presents, so reading a page never pays for them.
 */
export function useDocPresenter(title: string): { present: (body: string, opener: HTMLElement | null) => void; element: ReactNode } {
  const [shown, setShown] = useState<{ body: string; opener: HTMLElement | null } | null>(null);
  const element =
    shown === null ? null : (
      <Suspense fallback={null}>
        <DocPresentation title={title} body={shown.body} opener={shown.opener} onExit={() => setShown(null)} />
      </Suspense>
    );
  return { present: (body, opener) => setShown({ body, opener }), element };
}
