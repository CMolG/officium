import { docsPath } from "../backlog/search-links";

/** The page shown beside the open one (JAVA-809): carried in the address so Back, reload and a shared link keep it. */
export const BESIDE_PARAM = "beside";

/** The beside page, or null when there is none, it is blank, or it is the open page itself. */
export function besideOf(params: URLSearchParams, mainPath: string | null): string | null {
  const beside = params.get(BESIDE_PARAM)?.trim();
  return beside && beside !== mainPath ? beside : null;
}

/** The docs address of `mainPath` with `beside` next to it, or the plain page address when `beside` is null. */
export function hrefWithBeside(projectId: string, mainPath: string, beside: string | null): string {
  const base = docsPath(projectId, mainPath);
  return beside ? `${base}?${BESIDE_PARAM}=${encodeURIComponent(beside)}` : base;
}

/** Alt/Option+click: Ctrl, Cmd and Shift keep their browser meaning (new tab or window). */
export const isSplitClick = (event: { button: number; altKey: boolean; ctrlKey: boolean; metaKey: boolean; shiftKey: boolean }) =>
  event.button === 0 && event.altKey && !event.ctrlKey && !event.metaKey && !event.shiftKey;
