"use client";

import { RoadmapItem } from "./roadmap-item";
import { COLUMN_LABEL, columnsOf, type RoadmapEntry } from "./roadmap.shared";
import { Text } from "./text";

/*
 * Roadmap -- what a product is building, in four columns (Now, Following, Next, Later), each item with its
 * state in words and a Follow button (JAVA-2405, library board 23). It is ONE component: the site's product
 * page and a product's own pages both render this, and each passes its own data and its own follow handlers.
 *
 * It draws what it is given and nothing else: a product with no roadmap passes no items and the block is not
 * there at all (no heading, no empty frame). `onFollow` and `onStop` are optional: a visitor with no session
 * sees the roadmap and no buttons, so nothing in it asks a question that can only end in a 401.
 */

export interface RoadmapProps {
  items: readonly RoadmapEntry[];
  /** Keys of the items the person follows. */
  followed?: ReadonlySet<string>;
  /** The key whose follow or stop is in flight, so a second press does nothing. */
  busyKey?: string | null;
  onFollow?: (key: string) => void;
  onStop?: (key: string) => void;
  /** The block's heading, so a page keeps its own voice. */
  title?: string;
}

export function Roadmap({ items, followed, busyKey = null, onFollow, onStop, title = "Roadmap" }: RoadmapProps) {
  const groups = columnsOf(items);
  if (groups.length === 0) return null;

  return (
    <section data-jd-component="Roadmap" aria-label={title} className="flex flex-col gap-4 pb-12">
      <Text as="h2" type="display-xs" tone="fg">
        {title}
      </Text>
      <div className="flex flex-row flex-wrap gap-4">
        {groups.map(({ column, items: inColumn }) => (
          <div key={column} data-jd-column={column} className="flex min-w-[220px] flex-1 flex-col gap-2">
            <Text as="h3" type="kicker" tone="muted">
              {COLUMN_LABEL[column]}
            </Text>
            <ul className="flex flex-col gap-2">
              {inColumn.map((item) => (
                <RoadmapItem
                  key={item.key}
                  item={item}
                  following={followed?.has(item.key) ?? false}
                  busy={busyKey === item.key}
                  onFollow={onFollow}
                  onStop={onStop}
                />
              ))}
            </ul>
          </div>
        ))}
      </div>
    </section>
  );
}
