import type { GithubIssueIntake } from "../github-issue-repository";
import { ApiSpendCaps } from "./spend-caps";

/** `GET`/`PUT /projects/{id}/github/repositories/{owner}/{repo}/issues` (card://JAVA-2158). */
export class ApiGithubIssues extends ApiSpendCaps {
  async getGithubIssueIntake(projectId: string, repo: string): Promise<GithubIssueIntake> {
    return this.request<GithubIssueIntake>(`/projects/${projectId}/github/repositories/${repo}/issues`);
  }

  async setGithubIssueIntake(projectId: string, repo: string, enabled: boolean, label: string): Promise<GithubIssueIntake> {
    return this.request<GithubIssueIntake>(`/projects/${projectId}/github/repositories/${repo}/issues`, {
      method: "PUT",
      body: JSON.stringify({ enabled, label }),
    });
  }
}
