import type { WakeReasonSettings } from "../../configuration/wake-reasons";
import { ApiGithubIssues } from "./github-issues";

/** `GET /projects/{id}/wake-reasons` (JAVA-2870). The write stays with the Configuration page. */
export class ApiWakeReasons extends ApiGithubIssues {
  async getWakeReasons(projectId: string): Promise<WakeReasonSettings> {
    return this.request<WakeReasonSettings>(`/projects/${projectId}/wake-reasons`, { cache: "no-store" });
  }
}
