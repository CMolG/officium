import type { Metadata } from "next";

import { GlossaryView } from "@/components/configuration/glossary/GlossaryView";

export const metadata: Metadata = {
  title: "Officium — Glossary",
};

export default async function GlossaryPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  return <GlossaryView projectId={projectId} />;
}
