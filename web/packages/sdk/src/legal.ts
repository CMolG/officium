import { apiFetch } from "./platform/index";
export interface CurrentLegalText {
  textKey: string;
  revision: number;
  current: {
    textKey: string;
    version: string;
    document: string;
    digest: string;
  } | null;
  effectiveAt: string | null;
}
const pending = new Map<string, Promise<CurrentLegalText>>();
/** Fresh heads, with in-flight sharing for lists; a release never supplies fallback wording. */
export function currentLegalText(
  key: string,
  base?: string,
): Promise<CurrentLegalText> {
  const id = `${base ?? ""}/${key}`;
  const existing = base ? undefined : pending.get(id);
  if (existing) return existing;
  const path = `/legal/v1/current/${encodeURIComponent(key)}`;
  const call = (
    base
      ? fetch(`${base}${path}`, { cache: "no-store" })
      : apiFetch(`/api${path}`, { cache: "no-store" })
  )
    .then(async (response) => {
      if (!response.ok)
        throw new Error(
          "The current legal text is unavailable. Please try again.",
        );
      return response.json() as Promise<CurrentLegalText>;
    })
    .finally(() => pending.delete(id));
  if (!base) pending.set(id, call);
  return call;
}
