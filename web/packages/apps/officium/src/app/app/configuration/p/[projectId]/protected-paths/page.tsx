import type { Metadata } from "next";

import { ProtectedPathsView } from "@/components/configuration/protected-paths/ProtectedPathsView";

export const metadata: Metadata = {
  title: "Officium — Protected paths",
};

export default async function ProtectedPathsPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  return <ProtectedPathsView projectId={projectId} />;
}
