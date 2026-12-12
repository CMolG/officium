import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { MarkdownView, renderMermaidSvg } from "@javadaba/rich-text";

import { parseFileUri } from "../../lib/docs/doc-files";
import { bodyPagePath } from "../../lib/docs/doc-links";
import { makeSelfContained, type Inlining } from "./doc-export-offline";

/** The print rules a PDF is cut by: light paper, no margin surprises, and nothing that splits across two sheets. */
export const STYLE = `body{font:16px/1.6 system-ui,sans-serif;max-width:46rem;margin:2rem auto;padding:0 1rem;color:#111;background:#fff}
h1,h2,h3,h4{break-after:avoid}a{color:#0b57d0}
pre,code{font-family:ui-monospace,monospace;background:#f3f3f3}pre{padding:.75rem;overflow:auto;white-space:pre-wrap}
table{border-collapse:collapse}td,th{border:1px solid #ccc;padding:.25rem .5rem}img,svg{max-width:100%;height:auto}
@page{margin:18mm}
@media print{body{margin:0;max-width:none;color:#000}pre,table,img,figure,svg,blockquote{break-inside:avoid}}`;

const escapeHtml = (text: string) => text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

export interface ExportContext {
  /** The page's address in the app, absolute, so a link still opens it from a file on disk. */
  pageUrl: (path: string) => string;
  /** Where an attachment is read from (`doc://<page>/_files/<name>`), absolute. */
  fileUrl: (src: string) => string | null;
  /** The page's own path, to resolve its relative links. */
  path: string;
}

/**
 * A page as one self-contained HTML file (JAVA-811): attachment images are `data:` URIs, diagrams are inline SVG,
 * page links are absolute, and nothing in it runs or loads: no script, no `on*` attribute, no network source.
 */
export async function docToHtml(title: string, markdown: string, context: ExportContext): Promise<string> {
  const body = renderToStaticMarkup(
    createElement(MarkdownView, {
      markdown,
      headingIds: true,
      resolveImage: (src: string) => (parseFileUri(src) ? context.fileUrl(src) : null),
      renderLink: (href: string, children: unknown) => {
        const target = bodyPagePath(context.path, href);
        const attachment = parseFileUri(href);
        const to = target ? context.pageUrl(target) : attachment ? context.fileUrl(href) : /^#/.test(href) ? href : null;
        return to ? createElement("a", { href: to }, children as never) : createElement("span", null, children as never);
      },
    }),
  );
  const inlining: Inlining = { fetchData: fetchAsDataUri, renderDiagram: renderMermaidSvg };
  const content = await makeSelfContained(body, inlining);
  return `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>${escapeHtml(title)}</title><style>${STYLE}</style></head><body><h1>${escapeHtml(title)}</h1>${content}</body></html>`;
}

async function fetchAsDataUri(url: string): Promise<string | null> {
  try {
    const response = await fetch(url, { credentials: "include" });
    if (!response.ok) return null;
    const blob = await response.blob();
    return await new Promise<string>((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result));
      reader.onerror = () => reject(reader.error);
      reader.readAsDataURL(blob);
    });
  } catch {
    return null;
  }
}
