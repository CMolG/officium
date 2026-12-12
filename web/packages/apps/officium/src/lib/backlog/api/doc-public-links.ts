import type { DocPublicLink, DocPublicLinkRepository } from "../doc-public-link-repository";
import { ApiDocComments } from "./doc-comments";

export class ApiDocPublicLinks extends ApiDocComments implements DocPublicLinkRepository {
  private publicLinkUrl(projectId: string, path: string): string {
    return `/projects/${projectId}/docs/${path.split("/").map(encodeURIComponent).join("/")}/public-link`;
  }

  getDocPublicLink(projectId: string, path: string): Promise<DocPublicLink> {
    return this.request<DocPublicLink>(this.publicLinkUrl(projectId, path));
  }

  enableDocPublicLink(projectId: string, path: string): Promise<DocPublicLink> {
    return this.request<DocPublicLink>(this.publicLinkUrl(projectId, path), { method: "PUT" });
  }

  disableDocPublicLink(projectId: string, path: string): Promise<DocPublicLink> {
    return this.request<DocPublicLink>(this.publicLinkUrl(projectId, path), { method: "DELETE" });
  }
}
