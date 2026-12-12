/*
 * Only the bubble answers (Library 15 § Only the bubble answers): while a tour runs, everything on the
 * page but the tour's own layer is `inert` (no focus, no clicks, hidden from a screen reader's virtual
 * cursor), and the page does not scroll. `inert` cannot be undone on a descendant, so a part the
 * person must act on ("Try it") is kept by leaving inert every sibling that is not on its way up.
 */

/** Makes everything under `body` inert except the branches that hold a kept element. Returns the undo. */
export function inertOutside(keep: readonly Element[]): () => void {
  let owned = new Set<Element>();
  const observer = new MutationObserver(() => {
    const active = document.activeElement;
    isolate();
    // A portal can autofocus in the same commit that inserts it, before the observer runs.
    if (active?.closest("[inert]")) {
      document.querySelector<HTMLElement>("[data-jd-tour-next]")?.focus({ preventScroll: true });
    }
  });

  function isolate(): void {
    observer.disconnect();
    const nextOwned = new Set<Element>();
    const sweep = (parent: Element): void => {
      // Only a new sibling on an exposed branch needs attention.
      observer.observe(parent, { childList: true });
      for (const child of Array.from(parent.children)) {
        if (child.hasAttribute("data-jd-tour") || keep.includes(child)) continue;
        if (keep.some((kept) => child.contains(kept))) {
          sweep(child);
          continue;
        }
        if (!child.hasAttribute("inert")) {
          child.setAttribute("inert", "");
          nextOwned.add(child);
        } else if (owned.has(child)) {
          nextOwned.add(child);
        }
      }
    };
    sweep(document.body);
    for (const element of owned) {
      if (!nextOwned.has(element)) element.removeAttribute("inert");
    }
    owned = nextOwned;
  }

  isolate();
  return () => {
    observer.disconnect();
    for (const element of owned) element.removeAttribute("inert");
  };
}

/** Stops the page scrolling, keeping the scrollbar's gutter so nothing shifts sideways. Returns the undo. */
export function lockScroll(): () => void {
  let release = applyScrollLock();
  const resize = () => {
    release();
    release = applyScrollLock();
  };
  window.addEventListener("resize", resize);
  return () => {
    window.removeEventListener("resize", resize);
    release();
  };
}

function applyScrollLock(): () => void {
  const root = document.documentElement;
  const unlocked = root.getBoundingClientRect();
  const before = {
    overflow: inlineStyle(root, "overflow", "overflow-x", "overflow-y"),
    gutter: inlineStyle(root, "scrollbar-gutter"),
  };

  const gutter = window.innerWidth - root.clientWidth;
  const fixed = gutter > 0 ? fixedBoxes() : [];
  const restoreRootTransition = suspendTransitions([root]);
  // Native classic scrollbars can reserve their own space even while scrolling is disabled.
  const style = getComputedStyle(root);
  const reserveGutter = gutter > 0 && style.scrollbarGutter === "auto";
  if (reserveGutter) root.style.scrollbarGutter = "stable";
  root.style.overflow = "hidden";

  // Custom scrollbars can disappear despite a stable gutter. Recover the space on each edge.
  const locked = root.getBoundingClientRect();
  const left = Math.max(0, unlocked.left - locked.left);
  const right = Math.max(0, locked.right - unlocked.right);
  const marginLeft = style.marginLeft || "0px";
  const marginRight = style.marginRight || "0px";
  const spacing = inlineStyle(root, ...[left ? "margin-left" : "", right ? "margin-right" : ""].filter(Boolean));
  if (left) root.style.marginLeft = `calc(${marginLeft} + ${left}px)`;
  if (right) root.style.marginRight = `calc(${marginRight} + ${right}px)`;

  // Root margins restore flow. Viewport-fixed elements still resolve against the larger viewport.
  const shifted = fixed.filter(({ element, box }) => {
    const now = element.getBoundingClientRect();
    return now.left !== box.left || now.right !== box.right;
  });
  const shiftedElements = shifted.map(({ element }) => element);
  const restoreFixedTransitions = suspendTransitions(shiftedElements);
  for (const { element, insetLeft, insetRight } of shifted) {
    element.style.left = `${insetLeft + left}px`;
    element.style.right = `${insetRight + right}px`;
  }
  root.getBoundingClientRect();
  restoreFixedTransitions();
  restoreRootTransition();

  return () => {
    const restoreTransitions = suspendTransitions([root, ...shiftedElements]);
    spacing();
    before.overflow();
    if (reserveGutter) before.gutter();
    for (const { restore } of shifted) restore();
    root.getBoundingClientRect();
    restoreTransitions();
  };
}

// A geometry correction must take effect in one paint, even on surfaces with a global transition.
function suspendTransitions(elements: readonly HTMLElement[]): () => void {
  const restore = elements.map((element) => inlineStyle(element, "transition-property"));
  for (const element of elements) element.style.setProperty("transition-property", "none", "important");
  return () => restore.forEach((undo) => undo());
}

function fixedBoxes() {
  return Array.from(document.body.querySelectorAll("*")).flatMap((element) => {
    if (!(element instanceof HTMLElement) || element.closest("[data-jd-tour]")) return [];
    const style = getComputedStyle(element);
    if (style.position !== "fixed" || !element.getClientRects().length) return [];
    const insetLeft = parseFloat(style.left);
    const insetRight = parseFloat(style.right);
    if (!Number.isFinite(insetLeft) || !Number.isFinite(insetRight)) return [];
    return [{
      element,
      box: element.getBoundingClientRect(),
      insetLeft,
      insetRight,
      restore: inlineStyle(element, "left", "right"),
    }];
  });
}

function inlineStyle(element: HTMLElement, ...properties: string[]): () => void {
  const before = properties.map((name) => [name, element.style.getPropertyValue(name), element.style.getPropertyPriority(name)] as const);
  return () => {
    for (const [name] of before) element.style.removeProperty(name);
    for (const [name, value, priority] of before) {
      if (value) element.style.setProperty(name, value, priority);
    }
  };
}
