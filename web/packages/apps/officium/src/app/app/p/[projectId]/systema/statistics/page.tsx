import { redirect } from "next/navigation";

import { STATISTICS_DOMAINS } from "@/lib/systema/statistics";

/** The bare Statistics address leads to the first domain that has a page. */
export default async function StatisticsPage({ params }: { params: Promise<{ projectId: string }> }) {
  const { projectId } = await params;
  redirect(`/app/p/${encodeURIComponent(projectId)}/systema/statistics/${STATISTICS_DOMAINS[0]}`);
}
