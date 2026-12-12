import type { Metadata } from "next";

import { BASE_PATH } from "@/lib/site";

export const metadata: Metadata = { title: "Link not found", robots: { index: false, follow: false } };

/** The one answer for a link that opens nothing: it never says whether it was turned off, trashed or never existed. */
export default function SharedPageNotFound() {
  return (
    <main className="mx-auto flex max-w-xl flex-col gap-3 px-4 py-16 sm:px-6">
      <h1 className="text-2xl font-semibold">This link doesn&apos;t open a page.</h1>
      <p className="text-[color:var(--jd-muted)]">Whoever shared it may have turned it off.</p>
      <a href={`${BASE_PATH}/`} className="min-h-11 text-sm underline">
        What is Officium?
      </a>
    </main>
  );
}
