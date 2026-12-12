import { createElement, type ReactNode } from "react";
export interface StructuredNode {
  tag: string;
  attrs: Record<string, string>;
  children: (StructuredNode | string)[];
}

const TAGS = new Set([
  "p",
  "strong",
  "em",
  "a",
  "code",
  "ul",
  "ol",
  "li",
  "span",
  "div",
  "table",
  "thead",
  "tbody",
  "tr",
  "td",
  "th",
  "br",
]);

function render(node: StructuredNode | string, key: number): ReactNode {
  if (typeof node === "string") return node;
  if (!TAGS.has(node.tag))
    throw new Error("The legal text contains unsupported content.");
  const attrs = node.attrs;
  const href =
    attrs.href && /^(https?:\/\/|mailto:|\/(?!\/)|#)/i.test(attrs.href)
      ? attrs.href
      : undefined;
  return createElement(
    node.tag,
    {
      key,
      className: attrs.class,
      href: node.tag === "a" ? href : undefined,
      title: attrs.title,
      scope: attrs.scope,
      colSpan: attrs.colspan ? Number(attrs.colspan) : undefined,
      rowSpan: attrs.rowspan ? Number(attrs.rowspan) : undefined,
      "aria-label": attrs["aria-label"],
    },
    ...node.children.map(render),
  );
}

/** Registry content is data: only known text elements and safe link schemes can render. */
export function WebStructuredContent({
  nodes,
}: {
  nodes: (StructuredNode | string)[];
}) {
  return nodes.map(render);
}
