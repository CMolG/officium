import { Extension, type Editor } from "@tiptap/core";
import { Plugin, PluginKey, TextSelection, type EditorState, type Transaction } from "@tiptap/pm/state";
import { Decoration, DecorationSet } from "@tiptap/pm/view";

import { findMatches, replacementFor, type FindMatch, type FindOptions } from "./find-matches";

/**
 * Find and replace inside a page (JAVA-813), as one ProseMirror plugin: the state of the search,
 * the highlights as decorations (so they are never part of the document, and a co-editor in a live
 * room never sees them), and the commands the panel calls.
 */
export interface FindState extends FindOptions {
  open: boolean;
  matches: FindMatch[];
  /** Index into `matches`; -1 when there is none. */
  current: number;
  error: boolean;
}

export const findKey = new PluginKey<FindState>("jd-find-replace");

const CLOSED: FindState = { open: false, query: "", caseSensitive: false, regex: false, matches: [], current: -1, error: false };

type FindPatch = Partial<Pick<FindState, "open" | "query" | "caseSensitive" | "regex" | "current">>;

function search(state: EditorState, next: FindState, previous: FindState): FindState {
  const { matches, error } = next.open ? findMatches(state.doc, next) : { matches: [], error: undefined };
  const keep = previous.current >= 0 && next.current === previous.current;
  const current = matches.length === 0 ? -1 : Math.min(keep ? next.current : Math.max(next.current, 0), matches.length - 1);
  return { ...next, matches, current, error: Boolean(error) };
}

function reduce(tr: Transaction, previous: FindState, state: EditorState): FindState {
  const patch = tr.getMeta(findKey) as FindPatch | undefined;
  if (!patch && !tr.docChanged) return previous;
  if (patch) {
    const searchChanged = "query" in patch || "caseSensitive" in patch || "regex" in patch || "open" in patch;
    return search(state, { ...previous, ...patch, current: searchChanged && !("current" in patch) ? 0 : patch.current ?? previous.current }, previous);
  }
  // A document edit (a co-editor's included): look again, and keep the current match where it was.
  const mapped = previous.current >= 0 ? tr.mapping.map(previous.matches[previous.current]?.from ?? 0) : 0;
  const found = search(state, previous, { ...previous, current: -1 });
  const index = found.matches.findIndex((match) => match.from >= mapped);
  return { ...found, current: found.matches.length === 0 ? -1 : index === -1 ? 0 : index };
}

function decorations(state: EditorState): DecorationSet | null {
  const find = findKey.getState(state);
  if (!find?.open || find.matches.length === 0) return null;
  return DecorationSet.create(
    state.doc,
    find.matches.map((match, index) =>
      Decoration.inline(match.from, match.to, { class: index === find.current ? "jd-find-match jd-find-current" : "jd-find-match" }),
    ),
  );
}

function selectedQuery(state: EditorState): string | null {
  const { from, to, empty, $from } = state.selection;
  if (empty || !$from.sameParent(state.doc.resolve(to))) return null;
  return state.doc.textBetween(from, to);
}

export function findState(editor: Editor): FindState {
  return findKey.getState(editor.state) ?? CLOSED;
}

declare module "@tiptap/core" {
  interface Commands<ReturnType> {
    findReplace: {
      openFind: () => ReturnType;
      setFind: (patch: Partial<Pick<FindOptions, "query" | "caseSensitive" | "regex">>) => ReturnType;
      findNext: () => ReturnType;
      findPrevious: () => ReturnType;
      replaceCurrent: (text: string) => ReturnType;
      replaceAll: (text: string) => ReturnType;
      closeFind: () => ReturnType;
    };
  }
}

export const FindReplace = Extension.create({
  name: "findReplace",

  addCommands() {
    const step = (delta: 1 | -1) => () => ({ state, dispatch }: { state: EditorState; dispatch?: (tr: Transaction) => void }) => {
      const find = findKey.getState(state);
      if (!find || find.matches.length === 0) return false;
      const current = (find.current + delta + find.matches.length) % find.matches.length;
      dispatch?.(state.tr.setMeta(findKey, { current }).scrollIntoView());
      return true;
    };
    return {
      openFind: () => ({ state, dispatch }) => {
        const query = selectedQuery(state);
        dispatch?.(state.tr.setMeta(findKey, { open: true, ...(query ? { query } : {}) }));
        return true;
      },
      setFind: (patch) => ({ state, dispatch }) => {
        dispatch?.(state.tr.setMeta(findKey, patch));
        return true;
      },
      findNext: step(1),
      findPrevious: step(-1),
      replaceCurrent: (text) => ({ state, dispatch, editor }) => {
        const find = findKey.getState(state);
        const match = find?.matches[find.current];
        if (!find || !match || !editor.isEditable) return false;
        const inserted = replacementFor(state.doc, find, match, text);
        const tr = state.tr.insertText(inserted, match.from, match.to);
        // Move on past what was written, even when it contains the query itself.
        const after = findMatches(tr.doc, find).matches.findIndex((next) => next.from >= match.from + inserted.length);
        dispatch?.(tr.setMeta(findKey, { current: Math.max(after, 0) }));
        return true;
      },
      replaceAll: (text) => ({ state, dispatch, editor }) => {
        const find = findKey.getState(state);
        if (!find || find.matches.length === 0 || !editor.isEditable) return false;
        const tr = state.tr;
        // Last to first, so each position is still true when its turn comes: one transaction, one undo.
        for (const match of [...find.matches].reverse()) tr.insertText(replacementFor(state.doc, find, match, text), match.from, match.to);
        dispatch?.(tr);
        return true;
      },
      closeFind: () => ({ state, dispatch }) => {
        const find = findKey.getState(state);
        if (!find?.open) return false;
        const match = find.matches[find.current];
        const tr = state.tr.setMeta(findKey, { open: false });
        if (match) tr.setSelection(TextSelection.create(tr.doc, match.from, match.to));
        dispatch?.(tr);
        return true;
      },
    };
  },

  addKeyboardShortcuts() {
    // Only while the editor has focus: the panel's own inputs never handle it, so a second press
    // reaches the browser's find.
    return { "Mod-f": () => this.editor.commands.openFind() };
  },

  addProseMirrorPlugins() {
    return [
      new Plugin<FindState>({
        key: findKey,
        state: { init: () => CLOSED, apply: (tr, previous, _old, state) => reduce(tr, previous, state) },
        props: { decorations: decorations },
      }),
    ];
  },
});
