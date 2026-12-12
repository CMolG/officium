import { useState } from "react";
import { Search } from "lucide-react";
import { ShortcutKeys, Text } from "@javadaba/ui";

import { OPTION_HOVER, OPTION_ROW } from "./doc-page-option-row";

/**
 * "Find and replace" in Page options (JAVA-813): opens the page's find bar. The shortcut is shown on the row; a page the
 * visual editor cannot keep (it is stored as Markdown the editor would rewrite) says so in words instead of doing nothing.
 */
export function DocPageFindRow({ onFind, onClose }: { onFind: () => boolean; onClose: () => void }) {
  const [refused, setRefused] = useState(false);
  return (
    <>
      <button
        type="button"
        className={`${OPTION_ROW} ${OPTION_HOVER}`}
        onClick={() => {
          if (onFind()) onClose();
          else setRefused(true);
        }}
      >
        <span>Find and replace</span>
        <span className="flex flex-row items-center gap-2 text-xs text-[color:var(--jd-muted)]">
          <ShortcutKeys combo="Mod+F" />
          <Search size={14} aria-hidden="true" />
        </span>
      </button>
      {refused && (
        <Text role="status" className="px-3 pb-1 text-xs text-[color:var(--jd-muted)]">
          This page is kept as Markdown source, so the editor can&apos;t search it. Use your browser&apos;s find.
        </Text>
      )}
    </>
  );
}
