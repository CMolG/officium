import type { Metadata } from "next";

import { WakeReasonsView } from "@/components/configuration/wake-reasons/WakeReasonsView";

export const metadata: Metadata = {
  title: "Officium — Wake reasons",
};

export default async function WakeReasonsPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  return <WakeReasonsView projectId={projectId} />;
}
