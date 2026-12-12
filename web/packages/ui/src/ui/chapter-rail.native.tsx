import type { Chapter } from "./chapter-rail";

export type { Chapter };

/** The rail follows a web page's scroll through its DOM; a screen on Android has its own navigation, so it draws nothing. */
export function activeChapterOf(): null {
  return null;
}

export function ChapterRail(_props: { label: string; chapters: readonly Chapter[]; className?: string }) {
  return null;
}
