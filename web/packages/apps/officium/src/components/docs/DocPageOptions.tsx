import { useRef, useState } from "react";
import { Download, MoreHorizontal } from "lucide-react";
import { copyText, currentOrigin, printHtml, saveFile } from "@javadaba/sdk/platform";
import { Popover, PopoverContent, PopoverTrigger, Switch } from "@javadaba/ui";

import { OPTION_HOVER as HOVER, OPTION_ROW as ROW } from "./doc-page-option-row";
import { docsPath } from "../../lib/backlog/search-links";
import type { DocFileContext } from "../../lib/docs/doc-files";
import { docToHtml, type ExportContext } from "./doc-export-html";
import { DocPageFindRow } from "./DocPageFindRow";
import { DocPageOptionActions } from "./DocPageOptionActions";

/**
 * "Page options" (JAVA-795): the word count, and the page as Markdown, copied or downloaded exactly
 * as stored, plus the page's own moves (`DocPageOptionActions`). There is no width switch: every page
 * reads at full width (JAVA-1537).
 */
export function DocPageOptions({
  projectId,
  files,
  body,
  path,
  title,
  showWordCount,
  onShowWordCount,
  onMakeTemplate,
  onPresent,
  onShare,
  onViews,
  onMove,
  onDuplicate,
  onFind,
}: {
  projectId: string;
  /** Where the page's files are read from, so an HTML export can carry its images. */
  files?: DocFileContext;
  body: string;
  path: string;
  title: string;
  showWordCount: boolean;
  onShowWordCount: (next: boolean) => void;
  /** Absent where the page can't become a template: a viewer, Officium's own pages, a template itself. */
  onMakeTemplate?: () => void;
  onPresent?: (opener: HTMLElement | null) => void;
  /** Absent where the person cannot share the page to the web (JAVA-807). */
  onShare?: () => void;
  /** Absent where the app does not count the page's opens (JAVA-810). */
  onViews?: () => void;
  /** Absent where the person can't move or copy the page (JAVA-792). */
  onMove?: () => void;
  onDuplicate?: () => void;
  /** Present only where the page is being edited: opens its find bar, false when the page cannot be searched there (JAVA-813). */
  onFind?: () => boolean;
}) {
  const [open, setOpen] = useState(false);
  const trigger = useRef<HTMLButtonElement>(null);
  const [copy, setCopy] = useState<"idle" | "copied" | "refused">("idle");
  const absolute = (url: string | null | undefined) => (url ? new URL(url, currentOrigin()).href : null);
  const exportContext: ExportContext = {
    path,
    pageUrl: (target) => absolute(docsPath(projectId, target)) ?? "",
    fileUrl: (src) => absolute(files?.resolve(src)),
  };

  return (
    <Popover
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        if (!next) setCopy("idle");
      }}
    >
      <PopoverTrigger asChild>
        <button
          ref={trigger}
          type="button"
          aria-label="Page options"
          className="flex size-11 shrink-0 flex-row items-center justify-center rounded-[var(--radius-jd-sm)] border border-[color:var(--jd-control-border)] text-[color:var(--jd-muted)] hover:bg-[color:var(--jd-ink)]/[0.06] hover:text-[color:var(--jd-ink)]"
        >
          <MoreHorizontal size={16} aria-hidden="true" />
        </button>
      </PopoverTrigger>
      <PopoverContent align="end" className="max-h-96 w-72 max-w-72 overflow-y-auto p-1.5">
        <div className="flex flex-col gap-0.5">
          <label className={`${ROW} ${HOVER}`}>
            <span>Show word count</span>
            <Switch checked={showWordCount} aria-label="Show word count" onCheckedChange={onShowWordCount} />
          </label>
          <DocPageOptionActions onMove={onMove} onDuplicate={onDuplicate} onMakeTemplate={onMakeTemplate}
            onShare={onShare}
            onViews={onViews}
            onPresent={onPresent && (() => onPresent(trigger.current))}
            onClose={() => setOpen(false)} />
          {onFind && <DocPageFindRow onFind={onFind} onClose={() => setOpen(false)} />}
          <button
            type="button"
            className={`${ROW} ${HOVER}`}
            onClick={async () => setCopy((await copyText(`doc://${path}`)) ? "copied" : "refused")}
          >
            <span>Copy doc:// link</span>
          </button>
          <button
            type="button"
            className={`${ROW} ${HOVER}`}
            onClick={async () => setCopy((await copyText(body)) ? "copied" : "refused")}
          >
            <span>Copy as Markdown</span>
          </button>
          <button
            type="button"
            className={`${ROW} ${HOVER}`}
            onClick={() => void saveFile(new Blob([body], { type: "text/markdown;charset=utf-8" }), `${path.split("/").pop()}.md`)}
          >
            <span>Download as Markdown</span>
            <Download size={14} aria-hidden="true" />
          </button>
          <button
            type="button"
            className={`${ROW} ${HOVER}`}
            onClick={async () => void saveFile(new Blob([await docToHtml(title, body, exportContext)], { type: "text/html;charset=utf-8" }), `${path.split("/").pop()}.html`)}
          >
            <span>Download as HTML</span>
            <Download size={14} aria-hidden="true" />
          </button>
          <button type="button" className={`${ROW} ${HOVER}`} onClick={async () => printHtml(await docToHtml(title, body, exportContext))}>
            <span>Print or save as PDF</span>
          </button>
          {copy === "copied" && (
            <p role="status" className="px-3 pb-1 text-xs text-[color:var(--jd-muted)]">
              Copied
            </p>
          )}
          {copy === "refused" && (
            <p role="alert" className="px-3 pb-1 text-xs font-medium text-destructive">
              Couldn&apos;t copy: the browser didn&apos;t allow it. Download the file instead.
            </p>
          )}
        </div>
      </PopoverContent>
    </Popover>
  );
}
