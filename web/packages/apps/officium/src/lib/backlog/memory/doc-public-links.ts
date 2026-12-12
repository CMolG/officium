import { isBuiltinDocPath, BUILTIN_PREFIX } from "../../docs/doc-path";
import { ApiError } from "../api-error";
import type { DocPublicLink, DocPublicLinkRepository } from "../doc-public-link-repository";
import { newId } from "../format";
import { MemoryDocComments } from "./doc-comments";

/** The public link of a page as the API has it, without a server: one per page id, shown once when created. */
export class MemoryDocPublicLinks extends MemoryDocComments implements DocPublicLinkRepository {
  private readonly shared = new Set<string>();

  private sharedPage(projectId: string, path: string, write: boolean): string {
    this.requireRecord(projectId);
    const clean = this.requireDocPath(path);
    if (isBuiltinDocPath(clean)) {
      throw new ApiError("builtin_doc_read_only", `Pages under "${BUILTIN_PREFIX}/" are public already`, 403);
    }
    if (write) this.requireEditor(projectId);
    const page = this.readDoc(projectId, clean);
    if (write && page.publishedAt === null) {
      throw new ApiError("doc_not_published", "A draft cannot be shared: publish the page first", 409);
    }
    return page.id;
  }

  async getDocPublicLink(projectId: string, path: string): Promise<DocPublicLink> {
    return { enabled: this.shared.has(this.sharedPage(projectId, path, false)), url: null };
  }

  async enableDocPublicLink(projectId: string, path: string): Promise<DocPublicLink> {
    const id = this.sharedPage(projectId, path, true);
    if (this.shared.has(id)) return { enabled: true, url: null };
    this.shared.add(id);
    return { enabled: true, url: `https://javadaba.com/officium/s/${newId("share")}` };
  }

  async disableDocPublicLink(projectId: string, path: string): Promise<DocPublicLink> {
    this.shared.delete(this.sharedPage(projectId, path, true));
    return { enabled: false, url: null };
  }
}
