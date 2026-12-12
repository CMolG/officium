import type { DocFile } from "../types";
import { ApiDocSubscriptions } from "./doc-subscriptions";

/** A page's files and images (JAVA-798, officium-api.md §8.7): `…/docs/<path>/_files/<name>`, raw bytes in and out. */
export class ApiDocFiles extends ApiDocSubscriptions {
  private filesUrl(projectId: string, path: string): string {
    return `/projects/${projectId}/docs/${path.split("/").map(encodeURIComponent).join("/")}/_files`;
  }

  async uploadDocFile(projectId: string, path: string, name: string, file: Blob): Promise<DocFile> {
    return this.request<DocFile>(`${this.filesUrl(projectId, path)}/${encodeURIComponent(name)}`, {
      method: "PUT",
      headers: { "Content-Type": file.type || "application/octet-stream" },
      body: file,
    });
  }

  async listDocFiles(projectId: string, path: string): Promise<DocFile[]> {
    return this.request<DocFile[]>(this.filesUrl(projectId, path));
  }

  async deleteDocFile(projectId: string, path: string, name: string): Promise<void> {
    await this.request<void>(`${this.filesUrl(projectId, path)}/${encodeURIComponent(name)}`, { method: "DELETE" });
  }

  async exportDocCollection(projectId: string, collection: string): Promise<{ blob: Blob; filename: string }> {
    return this.download(`/projects/${projectId}/docs/${collection.split("/").map(encodeURIComponent).join("/")}:export`);
  }

  docFileUrl(projectId: string, path: string, name: string): string {
    return `${this.base}${this.filesUrl(projectId, path)}/${encodeURIComponent(name)}`;
  }
}
