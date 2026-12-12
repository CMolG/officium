import { useCallback, useMemo } from "react";
import { useRouter, useSearchParams } from "@javadaba/ui/navigation";

import { docsPath } from "../../lib/backlog/search-links";
import type { DocTreeNode } from "../../lib/backlog/types";
import { besideOf, hrefWithBeside } from "../../lib/docs/split-view";

/**
 * The split view's state (JAVA-809), kept in the address: opening pushes (Back closes it), closing and swapping
 * replace, and closing the main pane promotes the beside page to the open one.
 */
export function useSplitView(projectId: string, mainPath: string | null) {
  const router = useRouter();
  const params = useSearchParams();
  const beside = useMemo(() => besideOf(new URLSearchParams(params.toString()), mainPath), [params, mainPath]);

  const openBeside = useCallback(
    (path: string) => {
      if (mainPath && path !== mainPath) router.push(hrefWithBeside(projectId, mainPath, path));
    },
    [router, projectId, mainPath],
  );
  const closeBeside = useCallback(() => {
    if (mainPath) router.replace(hrefWithBeside(projectId, mainPath, null));
  }, [router, projectId, mainPath]);
  const closeMain = useCallback(() => {
    if (beside) router.push(docsPath(projectId, beside));
  }, [router, projectId, beside]);
  const swap = useCallback(() => {
    if (mainPath && beside) router.replace(hrefWithBeside(projectId, beside, mainPath));
  }, [router, projectId, mainPath, beside]);

  /** What the tree's `…` menu needs: the open page is never offered beside itself. */
  const nodeActions = useMemo(
    () => ({ openBeside: (node: DocTreeNode) => openBeside(node.path), canOpenBeside: (node: DocTreeNode) => mainPath !== null && node.path !== mainPath }),
    [openBeside, mainPath],
  );
  return { beside, openBeside, closeBeside, closeMain, swap, nodeActions };
}

/** The address a plain click on a page link opens: that page, with the beside page kept (JAVA-809). */
export function useHrefKeepingBeside(projectId: string): (path: string) => string {
  const params = useSearchParams();
  const raw = params.toString();
  return useCallback((path: string) => hrefWithBeside(projectId, path, besideOf(new URLSearchParams(raw), path)), [projectId, raw]);
}
