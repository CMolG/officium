import type { Metadata } from "next";

import { Suspense } from "react";

import { DomainStatisticsView } from "@/components/systema/statistics/DomainStatisticsView";

export const metadata: Metadata = {
  robots: { index: false, follow: false },
  title: "Officium — Statistics",
};

export default async function DomainStatisticsPage({ params }: { params: Promise<{ projectId: string; domain: string }> }) {
  const { projectId, domain } = await params;
  // `useSearchParams` (`?snapshot=`) needs a Suspense boundary above it or `next build` aborts the prerender.
  return (
    <Suspense fallback={null}>
      <DomainStatisticsView projectId={projectId} domain={domain} />
    </Suspense>
  );
}
