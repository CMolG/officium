export interface Inlining {
  /** A file as a `data:` URI, or null when it can't be read. */
  fetchData: (url: string) => Promise<string | null>;
  /** A Mermaid source as an SVG string, or null when it doesn't draw. */
  renderDiagram: (source: string) => Promise<string | null>;
}

/**
 * Turns the reading view's markup into one that stands alone (JAVA-811): attachment images become `data:`
 * URIs (an image that can't be read becomes its alt text), diagrams become inline SVG, and everything that
 * could run or reach out is removed: `<script>`, `on*` attributes, `javascript:` targets, and any other
 * source that is not `data:`.
 */
export async function makeSelfContained(html: string, inlining: Inlining): Promise<string> {
  const doc = new DOMParser().parseFromString(`<body>${html}</body>`, "text/html");
  doc.querySelectorAll("script, iframe, object, embed, link, style").forEach((node) => node.remove());
  await Promise.all([...doc.querySelectorAll("img")].map((img) => inlineImage(img, inlining)));
  await Promise.all([...doc.querySelectorAll("figure.jd-mermaid")].map((figure) => inlineDiagram(figure, inlining)));
  doc.querySelectorAll("*").forEach(strip);
  return doc.body.innerHTML;
}

async function inlineImage(img: HTMLImageElement, { fetchData }: Inlining) {
  const src = img.getAttribute("src") ?? "";
  const data = src.startsWith("data:") ? src : await fetchData(src);
  if (data) img.setAttribute("src", data);
  else img.replaceWith(img.ownerDocument.createTextNode(img.getAttribute("alt") || "Image not available"));
}

async function inlineDiagram(figure: Element, { renderDiagram }: Inlining) {
  const source = figure.querySelector("code.language-mermaid")?.textContent;
  if (!source) return;
  const svg = await renderDiagram(source);
  if (!svg) return;
  const holder = figure.ownerDocument.createElement("figure");
  holder.className = "jd-mermaid";
  holder.innerHTML = svg;
  holder.querySelectorAll("script, foreignObject script").forEach((node) => node.remove());
  figure.replaceWith(holder);
}

function strip(element: Element) {
  for (const { name, value } of [...element.attributes]) {
    const target = /^(href|src|xlink:href)$/i.test(name) ? value.trim().toLowerCase() : "";
    const unsafe = /^javascript:|^vbscript:/.test(target);
    const remote = name.toLowerCase() === "src" && !target.startsWith("data:");
    if (/^on/i.test(name) || unsafe || remote) element.removeAttribute(name);
  }
}
