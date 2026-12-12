"use client";

import { Text } from "@javadaba/ui";

import type { DocSettings } from "../../lib/backlog/types";
import { formatBytes } from "../../lib/docs/format-bytes";
import { ConfigSection } from "../configuration/ConfigSection";

/** What the project's documentation weighs, by kind. */
export function DocStorageSection({ storage }: { storage: DocSettings["storage"] }) {
  const rows = [
    ["Pages", storage.pagesBytes],
    ["History", storage.historyBytes],
    ["Attachments", storage.attachmentsBytes],
    ["Comments", storage.commentsBytes],
    ["Trash", storage.trashBytes],
  ] as const;
  return (
    <ConfigSection title="What the documentation takes" hint="Old versions take the most; a shorter history window frees them.">
      <dl className="flex flex-col" data-testid="doc-storage">
        {rows.map(([label, bytes]) => (
          <div key={label} className="flex flex-row justify-between gap-3 border-b border-[color:var(--jd-line)] py-2.5 text-sm">
            <dt>{label}</dt>
            <dd className="font-mono tabular-nums">{formatBytes(bytes)}</dd>
          </div>
        ))}
        <div className="flex flex-row justify-between gap-3 py-2.5 text-sm font-semibold">
          <dt>
            <Text>In all</Text>
          </dt>
          <dd className="font-mono tabular-nums">{formatBytes(Object.values(storage).reduce((sum, bytes) => sum + bytes, 0))}</dd>
        </div>
      </dl>
    </ConfigSection>
  );
}
