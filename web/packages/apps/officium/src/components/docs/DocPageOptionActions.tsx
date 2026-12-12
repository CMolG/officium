import { BarChart3, Copy, FolderInput, LayoutTemplate, Presentation, Share2 } from "lucide-react";

import { OPTION_HOVER, OPTION_ROW } from "./doc-page-option-row";

/**
 * The "Page options" that act on the page as a whole: Move to… and Duplicate (JAVA-792), and Make a template
 * (JAVA-801). Each opens a dialog of its own, so it closes the popover first. One that can't apply is absent.
 */
export function DocPageOptionActions({
  onMove,
  onDuplicate,
  onMakeTemplate,
  onPresent,
  onShare,
  onViews,
  onClose,
}: {
  onMove?: () => void;
  onDuplicate?: () => void;
  onMakeTemplate?: () => void;
  /** Absent where the page has no text to present. */
  onPresent?: () => void; // already bound to the opener
  onShare?: () => void;
  /** Absent where the app does not count the page's opens (JAVA-810). */
  onViews?: () => void;
  onClose: () => void;
}) {
  const row = `${OPTION_ROW} ${OPTION_HOVER}`;
  return (
    <>
      {onPresent && (
        <button type="button" className={row} onClick={() => (onClose(), onPresent())}>
          <span>Present</span>
          <Presentation size={14} aria-hidden="true" />
        </button>
      )}
      {onShare && (
        <button type="button" className={row} onClick={() => (onClose(), onShare())}>
          <span>Share…</span>
          <Share2 size={14} aria-hidden="true" />
        </button>
      )}
      {onViews && (
        <button type="button" className={row} onClick={() => (onClose(), onViews())}>
          <span>Page views</span>
          <BarChart3 size={14} aria-hidden="true" />
        </button>
      )}
      {onMove && (
        <button type="button" className={row} onClick={() => (onClose(), onMove())}>
          <span>Move to…</span>
          <FolderInput size={14} aria-hidden="true" />
        </button>
      )}
      {onDuplicate && (
        <button type="button" className={row} onClick={() => (onClose(), onDuplicate())}>
          <span>Duplicate</span>
          <Copy size={14} aria-hidden="true" />
        </button>
      )}
      {onMakeTemplate && (
        <button type="button" className={row} onClick={() => (onClose(), onMakeTemplate())}>
          <span>Make a template</span>
          <LayoutTemplate size={14} aria-hidden="true" />
        </button>
      )}
    </>
  );
}
