import type { Metadata } from "next";

import { Suspense } from "react";

import { CoverageView } from "@/components/systema/CoverageView";

export const metadata: Metadata = {
  robots: { index: false, follow: false },
  title: "Officium — Coverage",
};

export default async function CoveragePage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  // `useSearchParams` (`?snapshot=`) needs a Suspense boundary above it or `next build` aborts the prerender.
  return (
    <Suspense fallback={null}>
      <CoverageView projectId={projectId} />
    </Suspense>
  );
}
