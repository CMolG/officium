"use client";

import { useCallback, useState } from "react";
import { saveFile } from "@javadaba/sdk/platform";

import type { BacklogRepository } from "../../lib/backlog/repository";
import type { DocTreeNode } from "../../lib/backlog/types";

/** What the menu of a collection shows about its export: idle, running, or failed with the reason (JAVA-811). */
export type CollectionExportState = { path: string; phase: "running" } | { path: string; phase: "failed"; message: string } | null;

/**
 * "Export as Markdown (.zip)" of a collection. One export at a time: the second press while one runs does
 * nothing, and a failure keeps its reason on the node so the menu can offer "Retry export" (JAVA-811).
 */
export function useCollectionExport(projectId: string, repository: BacklogRepository, onDone: (message: string) => void) {
  const [state, setState] = useState<CollectionExportState>(null);

  const run = useCallback(
    async (node: DocTreeNode) => {
      if (state?.phase === "running") return;
      setState({ path: node.path, phase: "running" });
      try {
        const { blob, filename } = await repository.exportDocCollection(projectId, node.path);
        await saveFile(blob, filename);
        setState(null);
        onDone(`Exported ${node.name} as ${filename}.`);
      } catch (err) {
        // A bodyless answer has no statusText over HTTP/2: say it in words, never an empty reason or a bare code.
        const message = (err instanceof Error && err.message) || "The server couldn't build the archive. Try again.";
        setState({ path: node.path, phase: "failed", message });
        onDone(`Couldn't export ${node.name}: ${message}`);
      }
    },
    [state, repository, projectId, onDone],
  );

  return { state, run };
}
