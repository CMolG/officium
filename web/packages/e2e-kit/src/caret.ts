// Caret moves that mean the same thing on every host. On a Mac, Playwright's Chromium sends Home and End
// as scroll commands and has no command for Meta+End, so a spec that presses them never moves the caret
// there (JAVA-1990). The Mac spelling of each move is the one a Mac user types.
import type { Page } from "@playwright/test";

export type CaretMove = "lineStart" | "lineEnd" | "docStart" | "docEnd";

const MAC: Record<CaretMove, string> = {
  lineStart: "Meta+ArrowLeft",
  lineEnd: "Meta+ArrowRight",
  docStart: "Meta+ArrowUp",
  docEnd: "Meta+ArrowDown",
};

const OTHER: Record<CaretMove, string> = {
  lineStart: "Home",
  lineEnd: "End",
  docStart: "Control+Home",
  docEnd: "Control+End",
};

export function caretKey(move: CaretMove, platform: string, select = false): string {
  const key = (platform === "darwin" ? MAC : OTHER)[move];
  return select ? `Shift+${key}` : key;
}

type Target = Pick<Page, "keyboard"> | { press(key: string): Promise<void> };

/** Presses the caret move for the host the browser runs on, on a page or on a locator. */
export function pressCaret(target: Target, move: CaretMove, select = false): Promise<void> {
  const key = caretKey(move, process.platform, select);
  return "keyboard" in target ? target.keyboard.press(key) : target.press(key);
}
