"use client";

import { trackConversion } from "@javadaba/analytics";
import type { StorageFullCopy } from "../../lib/billing/storage-full";

/**
 * The sentence a full allowance says, with its one action. Shared by the meter and by every refusal,
 * so the words and the link are the same wherever the person runs out ([[JAVA-1008]]). The link, when
 * there is one, is the only thing that can be pressed on the line.
 */
export function StorageFullLine({ copy, placement }: { copy: StorageFullCopy; placement: string }) {
  return (
    <span className="flex min-w-0 flex-row flex-wrap items-center gap-x-2 text-xs font-medium text-[color:var(--jd-muted)]">
      <span>{copy.sentence}</span>
      {copy.action && (
        <a
          href={copy.action.href}
          className="underline underline-offset-2"
          onClick={() => trackConversion("upgrade_storage", { placement })}
        >
          {copy.action.label}
        </a>
      )}
    </span>
  );
}
