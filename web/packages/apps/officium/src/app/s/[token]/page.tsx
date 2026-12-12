import type { Metadata } from "next";
import { notFound } from "next/navigation";

import { PublicDocView } from "@/components/share/PublicDocView";
import { readPublicDoc } from "@/lib/public-doc";

export const dynamic = "force-dynamic";

/** A shared page is never indexed and never linked from anywhere: the link is the only way in (JAVA-807). */
const fallback: Metadata = {
  title: "Shared page",
  robots: { index: false, follow: false },
  referrer: "no-referrer",
};

type Props = { params: Promise<{ token: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const doc = await readPublicDoc((await params).token);
  return doc ? { title: doc.title, robots: { index: false, follow: false }, referrer: "no-referrer" } : fallback;
}

export default async function SharedPage({ params }: Props) {
  const doc = await readPublicDoc((await params).token);
  if (!doc) notFound();
  return <PublicDocView doc={doc} />;
}
