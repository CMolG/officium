import type { Metadata } from "next";

import { ObservabilityView } from "@/components/configuration/observability/ObservabilityView";

export const metadata: Metadata = {
  title: "Officium — Observability",
};

export default async function ObservabilityPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  return <ObservabilityView projectId={projectId} />;
}
