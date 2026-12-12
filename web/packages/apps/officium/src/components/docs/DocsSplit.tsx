"use client";

import type { ReactNode } from "react";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@javadaba/ui";
import { X } from "lucide-react";

import type { BacklogRepository } from "../../lib/backlog/repository";
import type { DocTreeNode } from "../../lib/backlog/types";
import { findNode } from "../../lib/docs/doc-tree";
import { DocBesidePane } from "./DocBesidePane";
import type { useSplitView } from "./use-split-view";

type Split = ReturnType<typeof useSplitView>;

/**
 * The open page, and beside it a second one read-only (JAVA-809). From 1024 px of window width two columns; below, a
 * two-option switcher shows one pane at a time. Each pane closes: closing the main one promotes the beside page.
 * Without a beside page the open page renders untouched.
 */
export function DocsSplit({
  projectId,
  repository,
  mainPath,
  collections,
  titles,
  liveTick,
  split,
  children,
}: {
  projectId: string;
  repository: BacklogRepository;
  mainPath: string;
  collections: DocTreeNode[];
  titles: ReadonlyMap<string, string>;
  liveTick: number;
  split: Split;
  children: ReactNode;
}) {
  const { beside } = split;
  if (!beside) return children;
  const mainTitle = titles.get(mainPath) ?? mainPath;
  const besideTitle = titles.get(beside) ?? beside;
  const pane = (
    <DocBesidePane
      key={beside}
      projectId={projectId}
      repository={repository}
      mainPath={mainPath}
      path={beside}
      node={findNode(collections, beside)}
      liveTick={liveTick}
      onSwap={split.swap}
      onClose={split.closeBeside}
    />
  );
  const closeMain = (
    <button type="button" aria-label={`Close ${mainTitle}`} onClick={split.closeMain} className="flex size-11 shrink-0 flex-row items-center justify-center rounded-[var(--radius-jd-sm)] text-[color:var(--jd-muted)] hover:text-[color:var(--jd-ink)] lg:size-8" data-testid="close-main">
      <X size={16} aria-hidden="true" />
    </button>
  );
  return (
    <Tabs
      defaultValue="main"
      data-testid="doc-split"
      className="flex min-h-0 min-w-0 flex-1 flex-col gap-3 lg:flex-row lg:gap-6"
    >
      <TabsList className="h-auto w-full lg:hidden" data-testid="doc-split-switcher">
        <TabsTrigger value="main" className="min-h-11 min-w-0 flex-1 truncate">{mainTitle}</TabsTrigger>
        <TabsTrigger value="beside" className="min-h-11 min-w-0 flex-1 truncate">{besideTitle}</TabsTrigger>
      </TabsList>
      <TabsContent value="main" forceMount className="group/split mt-0 min-h-0 min-w-0 flex-1 flex-col data-[state=active]:flex max-lg:data-[state=inactive]:hidden lg:flex" data-split="">
        <div className="flex flex-row justify-end">{closeMain}</div>
        {children}
      </TabsContent>
      <TabsContent value="beside" forceMount className="mt-0 min-h-0 min-w-0 flex-1 flex-col data-[state=active]:flex max-lg:data-[state=inactive]:hidden lg:flex lg:border-l lg:border-[color:var(--jd-line)] lg:pl-6">
        {pane}
      </TabsContent>
    </Tabs>
  );
}
