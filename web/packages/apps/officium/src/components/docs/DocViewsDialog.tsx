"use client";

import { Dialog, DialogContent, DialogDescription, DialogTitle } from "@javadaba/ui";

import type { DocInsightsRepository } from "../../lib/backlog/doc-insights-repository";
import { useReturnFocus } from "../../lib/backlog/use-return-focus";
import { DocInsightsPanel } from "./DocInsightsPanel";

/** "Page views" (JAVA-810): the page's last 30 days of opens, opened from Page options. */
export default function DocViewsDialog({
  repository,
  projectId,
  path,
  onClose,
}: {
  repository: DocInsightsRepository;
  projectId: string;
  path: string;
  onClose: () => void;
}) {
  const returnFocus = useReturnFocus();
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent {...returnFocus} className="max-w-md">
        <DialogTitle>Page views</DialogTitle>
        <DialogDescription>How often people opened this page in the app. Only counts: nobody is named.</DialogDescription>
        <DocInsightsPanel repository={repository} projectId={projectId} path={path} />
      </DialogContent>
    </Dialog>
  );
}
