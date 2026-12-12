/** A page shared to the web (JAVA-807): what the public read answers, and nothing else of the project. */
export interface PublicDoc {
  title: string;
  body: string;
  updatedAt: string;
}

/** Where the server-side render reaches the API; the public answer is the same one a crawler or a browser gets. */
const PUBLIC_API = (process.env.OFFICIUM_PUBLIC_API_URL ?? "https://javadaba.com/api").replace(/\/+$/, "");

/** The shared page behind a token, or `null` for any token that opens nothing (unknown, turned off, trashed, a draft). */
export async function readPublicDoc(token: string): Promise<PublicDoc | null> {
  const answer = await fetch(`${PUBLIC_API}/officium/v1/public/docs/${encodeURIComponent(token)}`, { cache: "no-store" });
  if (answer.status === 404) return null;
  if (!answer.ok) throw new Error(`The public page read failed with ${answer.status}`);
  return (await answer.json()) as PublicDoc;
}
