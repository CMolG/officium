"use client";

import { Button } from "./button";
import { STATE_LABEL, type RoadmapEntry } from "./roadmap.shared";
import { Text } from "./text";

/** One item of the roadmap: its title, its state written out, and a Follow / Stop button (JAVA-2405). */
export function RoadmapItem({
  item,
  following,
  busy,
  onFollow,
  onStop,
}: {
  item: RoadmapEntry;
  following: boolean;
  busy: boolean;
  onFollow?: (key: string) => void;
  onStop?: (key: string) => void;
}) {
  return (
    <li
      data-jd-component="RoadmapItem"
      className="flex flex-col gap-2 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] bg-[color:var(--jd-page)] p-3"
    >
      <Text as="span" type="ui" tone="fg">
        {item.title}
      </Text>
      <Text as="span" type="caption" tone="muted" data-jd-state={item.state}>
        {STATE_LABEL[item.state]}
      </Text>
      {onFollow && onStop ? (
        <Button
          variant="outline"
          register="ui"
          size="sm"
          busy={busy}
          aria-pressed={following}
          aria-label={`${following ? "Stop following" : "Follow"} ${item.title}`}
          onClick={() => (following ? onStop(item.key) : onFollow(item.key))}
        >
          {following ? "Stop" : "Follow"}
        </Button>
      ) : null}
    </li>
  );
}
