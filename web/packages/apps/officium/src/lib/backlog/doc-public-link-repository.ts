/** Whether a page is shared to the web, and its address on the one call that made it (JAVA-807, officium-api §8.7). */
export interface DocPublicLink {
  enabled: boolean;
  /** Only the answer that created the link carries it: the server keeps the token's hash, not the token. */
  url: string | null;
}

/** Sharing one page through a public link. Owners and editors turn it on and off; any member reads whether it is on. */
export interface DocPublicLinkRepository {
  getDocPublicLink(projectId: string, path: string): Promise<DocPublicLink>;
  /** `doc_not_published` (409) for a draft, `builtin_doc_read_only` (403) for Officium's own pages. */
  enableDocPublicLink(projectId: string, path: string): Promise<DocPublicLink>;
  disableDocPublicLink(projectId: string, path: string): Promise<DocPublicLink>;
}
