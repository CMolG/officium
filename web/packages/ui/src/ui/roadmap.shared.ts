/*
 * What the product roadmap means (JAVA-2405): the four columns, the three states shown and the item the
 * public projection (`GET /public/v1/roadmap/{product}`) answers. The page fetches; the component only draws.
 */

export const ROADMAP_COLUMNS = ["now", "following", "next", "later"] as const;
export type RoadmapColumn = (typeof ROADMAP_COLUMNS)[number];
export type RoadmapState = "planned" | "building" | "testing";

export interface RoadmapEntry {
  key: string;
  title: string;
  column: RoadmapColumn;
  state: RoadmapState;
}

export const COLUMN_LABEL: Record<RoadmapColumn, string> = {
  now: "Now",
  following: "Following",
  next: "Next",
  later: "Later",
};

/** The state is always written, never colour alone. */
export const STATE_LABEL: Record<RoadmapState, string> = {
  planned: "Planned",
  building: "Building",
  testing: "Testing",
};

/** The columns that hold something, in order: an empty column is not drawn. */
export function columnsOf(items: readonly RoadmapEntry[]): { column: RoadmapColumn; items: RoadmapEntry[] }[] {
  return ROADMAP_COLUMNS.map((column) => ({ column, items: items.filter((item) => item.column === column) })).filter(
    (group) => group.items.length > 0,
  );
}
