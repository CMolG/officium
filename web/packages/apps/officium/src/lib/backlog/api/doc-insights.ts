import type { DocInsights, DocInsightsRepository } from "../doc-insights-repository";
import { ApiDocStars } from "./doc-stars";

export class ApiDocInsights extends ApiDocStars implements DocInsightsRepository {
  getDocInsights(projectId: string, path: string): Promise<DocInsights> {
    return this.request<DocInsights>(`/projects/${projectId}/docs/${path.split("/").map(encodeURIComponent).join("/")}/views`);
  }
}
