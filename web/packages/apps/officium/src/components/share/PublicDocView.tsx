"use client";

import { MarkdownView } from "@javadaba/rich-text";

import type { PublicDoc } from "@/lib/public-doc";
import { resolvePublicImage } from "@/lib/public-image";
import { BASE_PATH } from "@/lib/site";

/** A page read by someone with no account: its title, its text, when it changed, and where it came from. */
export function PublicDocView({ doc }: { doc: PublicDoc }) {
  return (
    <main className="mx-auto flex max-w-3xl flex-col gap-6 px-4 py-10 sm:px-6">
      <article className="flex flex-col gap-4">
        <h1 className="text-3xl font-semibold">{doc.title}</h1>
        <p className="text-xs text-[color:var(--jd-muted)]">{`Updated ${doc.updatedAt.slice(0, 10)}`}</p>
        <MarkdownView markdown={doc.body} className="text-base leading-relaxed" resolveImage={resolvePublicImage} />
      </article>
      <footer className="flex flex-row flex-wrap items-center justify-between gap-3 border-t border-[color:var(--jd-line)] pt-4 text-sm">
        <a href={`${BASE_PATH}/`} className="min-h-11 py-2 underline">
          Shared with Officium
        </a>
        <a href="mailto:support@javadaba.com?subject=Report%20a%20shared%20page" className="min-h-11 py-2 text-[color:var(--jd-muted)] underline">
          Report this page
        </a>
      </footer>
    </main>
  );
}
