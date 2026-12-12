"use client";

import { useEffect, useState } from "react";
import { copyText } from "@javadaba/sdk/platform";
import { Button, Dialog, DialogContent, DialogDescription, DialogFooter, DialogTitle } from "@javadaba/ui";

import type { DocPublicLink, DocPublicLinkRepository } from "../../lib/backlog/doc-public-link-repository";
import { useReturnFocus } from "../../lib/backlog/use-return-focus";

type Shown = { link: DocPublicLink } | { problem: string } | null;

function problemOf(error: unknown): string {
  return error instanceof Error && error.message ? error.message : "Something went wrong. Try again.";
}

/**
 * Share one page to the web through a link anyone can open without an account (JAVA-807). The server keeps only a hash
 * of the link, so the address is shown once, when it is created: a page that is already shared says so, and turning
 * sharing off and on again gives a new address.
 */
export default function DocShareDialog({
  repository,
  projectId,
  path,
  onChange,
  onClose,
}: {
  repository: DocPublicLinkRepository;
  projectId: string;
  path: string;
  /** Tells the page whether it is shared, so its Public badge follows the dialog. */
  onChange?: (enabled: boolean) => void;
  onClose: () => void;
}) {
  const returnFocus = useReturnFocus();
  const [shown, setShown] = useState<Shown>(null);
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState<"idle" | "copied" | "refused">("idle");

  useEffect(() => {
    let current = true;
    repository.getDocPublicLink(projectId, path).then(
      (link) => current && setShown({ link }),
      (error) => current && setShown({ problem: problemOf(error) }),
    );
    return () => {
      current = false;
    };
  }, [repository, projectId, path]);

  async function change(enable: boolean) {
    setBusy(true);
    setCopied("idle");
    try {
      const link = enable ? await repository.enableDocPublicLink(projectId, path) : await repository.disableDocPublicLink(projectId, path);
      setShown({ link });
      onChange?.(link.enabled);
    } catch (error) {
      setShown({ problem: problemOf(error) });
    }
    setBusy(false);
  }

  const link = shown && "link" in shown ? shown.link : null;
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent {...returnFocus} className="max-w-md">
        <DialogTitle>Share to the web</DialogTitle>
        <DialogDescription>Anyone with the link can read this page, without an account. Pages under it stay private.</DialogDescription>
        <div className="flex flex-col gap-3">
          <p className="text-xs text-[color:var(--jd-muted)]">Shown: the title, the text, the date it was updated and this page&apos;s files. Hidden: names, comments, history and every other page.</p>
          {shown === null && <p role="status" className="text-sm text-[color:var(--jd-muted)]">Loading…</p>}
          {shown && "problem" in shown && <p role="alert" className="text-sm text-destructive">{shown.problem}</p>}
          {link && !link.enabled && <p className="text-sm text-[color:var(--jd-muted)]">This page is not shared.</p>}
          {link?.enabled && link.url && (
            <div className="flex min-w-0 flex-col gap-2">
              <input readOnly aria-label="Public link" value={link.url} className="min-h-11 w-full min-w-0 rounded-[var(--radius-jd-sm)] border border-[color:var(--jd-control-border)] bg-transparent px-3 font-mono text-xs" />
              <p className="text-xs text-[color:var(--jd-muted)]">Copy it now: it is shown only when it is created. Turning sharing off and on again makes a new link.</p>
            </div>
          )}
          {link?.enabled && !link.url && (
            <p className="text-sm text-[color:var(--jd-muted)]">This page is shared. The link is shown only when it is created: turn sharing off and on again to get a new one.</p>
          )}
          {copied === "copied" && <p role="status" className="text-xs text-[color:var(--jd-muted)]">Copied</p>}
          {copied === "refused" && <p role="alert" className="text-xs text-destructive">Couldn&apos;t copy: select the link and copy it by hand.</p>}
        </div>
        <DialogFooter className="border-t border-[color:var(--jd-line)] pt-4">
          <Button type="button" register="ui" variant="ghost" onClick={onClose}>
            <span>Close</span>
          </Button>
          {link?.enabled && link.url && (
            <Button type="button" register="ui" variant="outline" onClick={async () => setCopied((await copyText(link.url ?? "")) ? "copied" : "refused")}>
              <span>Copy link</span>
            </Button>
          )}
          {link?.enabled && (
            <Button type="button" register="ui" variant="outline" disabled={busy} onClick={() => void change(false)}>
              <span>{busy ? "Working…" : "Turn off sharing"}</span>
            </Button>
          )}
          {link && !link.enabled && (
            <Button type="button" register="ui" disabled={busy} onClick={() => void change(true)}>
              <span>{busy ? "Working…" : "Create public link"}</span>
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
