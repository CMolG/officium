import type { Metadata } from "next";

import { Suspense } from "react";

import { ControlBranchesView } from "@/components/systema/ControlBranchesView";

export const metadata: Metadata = {
  robots: { index: false, follow: false },
  title: "Officium — Control branches",
};

export default async function ControlBranchesPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  // `useSearchParams` (`?snapshot=`) needs a Suspense boundary above it or `next build` aborts the prerender.
  return (
    <Suspense fallback={null}>
      <ControlBranchesView projectId={projectId} />
    </Suspense>
  );
}
