import type { ShortcutGroup } from "@javadaba/ui";

/**
 * Every key the documentation answers to (JAVA-799), written once: the shortcuts that are bound
 * (`useDocShortcuts`, the contents toggle) read their combos from here, and the sheet `?` opens lists the
 * same table, so the sheet cannot say a key that is not bound. The tree's and the editor's keys are
 * bound where those pieces live; they are here to be listed.
 */
export const DOC_SHORTCUTS = {
  menu: "Mod+K",
  sidebar: "Mod+.",
  help: "?",
  contents: "Ctrl+Alt+H",
} as const;

/**
 * The keys of a presentation (JAVA-808): `usePresentation` binds exactly these, and the sheet's "While presenting"
 * group is built from them, so a key cannot be listed without being bound or bound without being listed. A combo is
 * `event.key` with an optional `Shift+` in front; Space is spelled out.
 */
export const PRESENT_KEYS = {
  next: { combos: ["ArrowRight", "ArrowDown", "PageDown", "Space"], label: "Next slide" },
  previous: { combos: ["ArrowLeft", "ArrowUp", "PageUp", "Shift+Space"], label: "Previous slide" },
  first: { combos: ["Home"], label: "First slide" },
  last: { combos: ["End"], label: "Last slide" },
  fullscreen: { combos: ["F"], label: "Enter or leave full screen" },
  exit: { combos: ["Escape"], label: "Stop presenting" },
} as const;

export type PresentAction = keyof typeof PRESENT_KEYS;

/** The action a key press asks for, or null when the presentation does not own that key. */
export function presentActionFor(event: { key: string; shiftKey: boolean }): PresentAction | null {
  const name = event.key === " " ? "Space" : event.key.length === 1 ? event.key.toUpperCase() : event.key;
  const combo = event.shiftKey && name === "Space" ? "Shift+Space" : name;
  for (const [action, entry] of Object.entries(PRESENT_KEYS)) {
    if ((entry.combos as readonly string[]).includes(combo)) return action as PresentAction;
  }
  return null;
}

export const DOC_SHORTCUT_GROUPS: ShortcutGroup[] = [
  {
    heading: "Anywhere in the documentation",
    shortcuts: [
      { combo: DOC_SHORTCUTS.menu, label: "Open the command menu" },
      { combo: DOC_SHORTCUTS.sidebar, label: "Hide or show the sidebar" },
      { combo: DOC_SHORTCUTS.help, label: "Show these shortcuts" },
      { combo: DOC_SHORTCUTS.contents, label: "Show or hide the page contents" },
    ],
  },
  {
    heading: "In the page tree",
    shortcuts: [
      { combo: "ArrowDown", label: "Next page" },
      { combo: "ArrowUp", label: "Previous page" },
      { combo: "ArrowRight", label: "Open a collection" },
      { combo: "ArrowLeft", label: "Close a collection" },
      { combo: "Alt+ArrowUp", label: "Move a page up among its siblings" },
      { combo: "Alt+ArrowDown", label: "Move a page down among its siblings" },
    ],
  },
  {
    heading: "While presenting a page",
    shortcuts: Object.values(PRESENT_KEYS).flatMap((entry) => entry.combos.map((combo) => ({ combo, label: entry.label }))),
  },
  {
    heading: "While editing a page",
    shortcuts: [
      { combo: "Mod+S", label: "Save" },
      { combo: "Mod+Enter", label: "Save" },
      { combo: "Mod+F", label: "Find and replace in the page" },
      { combo: "Alt+F10", label: "Go to the formatting toolbar" },
    ],
  },
];
