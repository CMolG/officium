"use client";

import { useEffect, useRef, useState } from "react";
import { Button } from "@javadaba/ui";
import { X } from "lucide-react";

import type { BacklogRepository } from "../../lib/backlog/repository";
import type { DocPage, DocTreeNode } from "../../lib/backlog/types";
import { hrefWithBeside } from "../../lib/docs/split-view";
import { DocBody } from "./DocBody";
import { DocNodeIcon } from "./DocNodeIcon";

type Loaded = { path: string; page: DocPage | null; failed: boolean };

/**
 * The page read beside the open one (JAVA-809): read-only and live, re-read when the project's pages change
 * (`liveTick`). Links inside it move this pane, not the main page. "Open here" swaps the two.
 */
export function DocBesidePane({
  projectId,
  repository,
  mainPath,
  path,
  node,
  liveTick,
  onSwap,
  onClose,
}: {
  projectId: string;
  repository: BacklogRepository;
  mainPath: string;
  path: string;
  node: DocTreeNode | null;
  liveTick: number;
  onSwap: () => void;
  onClose: () => void;
}) {
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    let current = true;
    repository.getDoc(projectId, path).then(
      (page) => current && setLoaded({ path, page, failed: false }),
      () => current && setLoaded({ path, page: null, failed: true }),
    );
    return () => {
      current = false;
    };
  }, [repository, projectId, path, liveTick]);
  useEffect(() => {
    const active = heading.current?.ownerDocument.activeElement;
    const typing = active instanceof HTMLElement && (active.isContentEditable || /^(input|textarea|select)$/i.test(active.tagName));
    if (!typing) heading.current?.focus();
  }, [path]);

  const settled = loaded?.path === path ? loaded : null;
  const title = settled?.page?.title ?? node?.name ?? path;
  return (
    <section aria-label="Page beside" data-testid="doc-beside" className="flex min-h-0 min-w-0 flex-1 flex-col md:overflow-y-auto md:overscroll-contain">
      <header className="flex min-w-0 flex-row items-center gap-2 pb-3">
        <DocNodeIcon icon={node?.icon ?? null} color={node?.iconColor ?? null} isSection={false} size={18} />
        <h2 ref={heading} tabIndex={-1} title={title} className="min-w-0 flex-1 truncate text-lg font-semibold outline-none">
          {title}
        </h2>
        {settled?.page && (
          <Button type="button" register="ui" variant="outline" size="sm" className="min-h-11 sm:min-h-0" onClick={onSwap}>
            Open here
          </Button>
        )}
        <Button type="button" register="ui" variant="ghost" size="icon" aria-label={`Close ${title}`} onClick={onClose}>
          <X size={16} aria-hidden="true" />
        </Button>
      </header>
      {settled === null ? (
        <p role="status" className="text-sm text-[color:var(--jd-muted)]">Loading…</p>
      ) : settled.page ? (
        <DocBody projectId={projectId} path={path} body={settled.page.body} headingIds={false} hrefFor={(target) => hrefWithBeside(projectId, mainPath, target)} />
      ) : (
        <p role="alert" className="text-sm">This page doesn&apos;t exist, or you can&apos;t read it. Close this pane to go on with the open page.</p>
      )}
    </section>
  );
}
