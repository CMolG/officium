import type { Metadata } from "next";

import { CapabilitiesView } from "@/components/configuration/capabilities/CapabilitiesView";

export const metadata: Metadata = {
  title: "Officium — Capabilities",
};

export default async function CapabilitiesPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  return <CapabilitiesView projectId={projectId} />;
}
