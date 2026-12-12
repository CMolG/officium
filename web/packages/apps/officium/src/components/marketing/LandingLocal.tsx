import { Panel, Text } from "@javadaba/ui";

import { CLOUD_ONLY_ROWS, OFFICIUM_LOCAL } from "@/lib/editions";

/**
 * The free self-hosted edition, said inside the plans band (a `div` in `#pricing`, never a section:
 * the page keeps seven). Its link is secondary; "Open Officium" stays the one primary action.
 * Facts come from `src/lib/editions.ts`, checked against the Local README.
 */
export function LandingLocal() {
  return (
    <Panel material="plain" radius="bento" className="mt-4 flex flex-col gap-4 p-6" data-testid="landing-local">
      <div className="flex flex-col gap-2">
        <Text type="h3" as="h3">
          Free to self-host
        </Text>
        <Text size="sm" tone="muted" className="max-w-prose text-pretty">
          Officium also runs on your machine for free. {OFFICIUM_LOCAL.summary} Source-available ({OFFICIUM_LOCAL.licence}).
        </Text>
      </div>
      <div className="flex flex-col gap-2">
        <Text size="sm" tone="muted">
          Only in the Cloud:
        </Text>
        <ul className="m-0 flex list-disc flex-col gap-1 pl-5 text-sm">
          {CLOUD_ONLY_ROWS.map((row) => (
            <li key={row.feature} className="text-pretty">
              {row.feature}
            </li>
          ))}
        </ul>
      </div>
      <a
        href={OFFICIUM_LOCAL.repoUrl}
        target="_blank"
        rel="noopener"
        aria-label={`${OFFICIUM_LOCAL.repoLabel} (opens GitHub in a new tab)`}
        className="inline-flex min-h-11 w-fit items-center gap-1 rounded text-sm font-medium underline underline-offset-4 hover:text-[color:var(--jd-accent-mark)] focus-visible:outline-2 focus-visible:outline-offset-2"
      >
        {OFFICIUM_LOCAL.repoLabel} <span aria-hidden>↗</span>
      </a>
    </Panel>
  );
}
