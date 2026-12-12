import type { DocSortMode, DocStar, DocTreeNode } from "../../lib/backlog/types";

/** What the tree can do to one node; the `…` menu and the feedback layer's menu share it (ADR 0029). */
export interface DocNodeActions {
  addPage: (node: DocTreeNode) => void;
  createOverview: (node: DocTreeNode) => void;
  chooseAppearance: (node: DocTreeNode) => void;
  setSortMode: (node: DocTreeNode, mode: DocSortMode) => void;
  deleteNode: (node: DocTreeNode) => void;
  moveTo: (node: DocTreeNode) => void;
  duplicate: (node: DocTreeNode) => void;
  /** Stars or unstars the node's page, or the node as a collection (JAVA-799). */
  toggleStar: (node: DocTreeNode, kind: DocStar["kind"]) => void;
  isStarred: (node: DocTreeNode, kind: DocStar["kind"]) => boolean;
  /** Watches or stops watching a collection (JAVA-814). */
  toggleWatch: (node: DocTreeNode) => void;
  isWatched: (node: DocTreeNode) => boolean;
  /** A blank template offered in this collection (JAVA-801). */
  newTemplate: (node: DocTreeNode) => void;
  /** Markdown files picked to become pages under the node: the keyboard and touch way to the drop. */
  importFiles: (node: DocTreeNode) => void;
  /** Opens the node's page read-only beside the open one (JAVA-809). */
  openBeside: (node: DocTreeNode) => void;
  /** Whether there is an open page to put it beside, and the node is a different one. */
  canOpenBeside: (node: DocTreeNode) => boolean;
  /** Downloads a collection as a Markdown zip (JAVA-811). Absent where nothing is kept to export (the demo). */
  exportCollection?: (node: DocTreeNode) => void;
  /** What the node's export is doing: a running one shows as pending, a failed one offers a retry. */
  exportState?: (node: DocTreeNode) => { phase: "running" } | { phase: "failed"; message: string } | null;
}

export interface DocNodeAction {
  id:
    | "star-page"
    | "star-collection"
    | "watch-collection"
    | "open-beside"
    | "export-collection"
    | "add-page"
    | "new-template"
    | "import-files"
    | "create-overview"
    | "appearance"
    | "sort"
    | "move"
    | "duplicate"
    | "delete";
  label: string;
  run: () => void;
  danger?: boolean;
}

/**
 * The actions a node offers, in order. Starring is personal, so a viewer has it too; for a viewer nothing
 * else is shown: no edit entry ever appears.
 */
export function nodeActions(node: DocTreeNode, canWrite: boolean, actions: DocNodeActions): DocNodeAction[] {
  const list: DocNodeAction[] = [];
  const star = (kind: DocStar["kind"], noun: string) => {
    const starred = actions.isStarred(node, kind);
    list.push({ id: kind === "page" ? "star-page" : "star-collection", label: `${starred ? "Unstar" : "Star"} ${noun}`, run: () => actions.toggleStar(node, kind) });
  };
  if (node.page) star("page", "page");
  if (node.depth === 1) star("collection", "collection");
  if (node.depth === 1) list.push({ id: "watch-collection", label: actions.isWatched(node) ? "Stop watching collection" : "Watch collection", run: () => actions.toggleWatch(node) });
  if (node.depth === 1 && actions.exportCollection) {
    const exporting = actions.exportState?.(node);
    const label = exporting?.phase === "running" ? "Exporting…" : exporting?.phase === "failed" ? "Retry export (it failed)" : "Export as Markdown (.zip)";
    const exportCollection = actions.exportCollection;
    list.push({ id: "export-collection", label, run: () => (exporting?.phase === "running" ? undefined : exportCollection(node)) });
  }
  if (node.page && actions.canOpenBeside(node)) list.push({ id: "open-beside", label: "Open in split view", run: () => actions.openBeside(node) });
  if (!canWrite) return list;
  list.push({ id: "add-page", label: "Add a page inside", run: () => actions.addPage(node) });
  if (node.depth === 1) list.push({ id: "new-template", label: "New template here", run: () => actions.newTemplate(node) });
  list.push({ id: "import-files", label: "Import Markdown files…", run: () => actions.importFiles(node) });
  if (!node.page) list.push({ id: "create-overview", label: "Create the overview page", run: () => actions.createOverview(node) });
  list.push({ id: "appearance", label: "Icon and color", run: () => actions.chooseAppearance(node) });
  list.push({ id: "move", label: "Move to…", run: () => actions.moveTo(node) });
  if (node.page) list.push({ id: "duplicate", label: "Duplicate", run: () => actions.duplicate(node) });
  if (node.children.length > 0) {
    const next: DocSortMode = node.sortMode === "alphabetical" ? "manual" : "alphabetical";
    list.push({
      id: "sort",
      label: next === "alphabetical" ? "Sort pages A to Z" : "Sort pages by hand",
      run: () => actions.setSortMode(node, next),
    });
  }
  if (node.depth === 1 && !node.page && node.children.length === 0 && node.version > 0) {
    list.push({ id: "delete", label: "Delete this empty collection", run: () => actions.deleteNode(node), danger: true });
  }
  return list;
}
