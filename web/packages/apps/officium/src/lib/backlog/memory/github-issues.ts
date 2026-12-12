import { ApiError } from "../api-error";
import type { GithubIssueIntake } from "../github-issue-repository";
import { MemorySpendCaps } from "./spend-caps";

const DEFAULT_LABEL = "officium";

/** The issues lane on the demo (card://JAVA-2158): a switch per connected repository, off until the owner sets it. */
export class MemoryGithubIssues extends MemorySpendCaps {
  private readonly issueIntake = new Map<string, Pick<GithubIssueIntake, "enabled" | "label">>();
  private readonly issuesPermission = new Map<string, GithubIssueIntake["issuesPermission"]>();

  /** Test-only (`simulateGithubIssuesPermission`): what the repository's installation granted for Issues. */
  setGithubIssuesPermission(repo: string, state: GithubIssueIntake["issuesPermission"]): void {
    this.issuesPermission.set(repo, state);
  }

  private issueView(repo: string, saved: Pick<GithubIssueIntake, "enabled" | "label">): GithubIssueIntake {
    const issuesPermission = this.issuesPermission.get(repo) ?? "unknown";
    return {
      ...saved,
      issuesPermission,
      approvalUrl: issuesPermission === "missing" ? `https://github.com/settings/installations/${repo}` : null,
    };
  }

  async getGithubIssueIntake(projectId: string, repo: string): Promise<GithubIssueIntake> {
    this.requireGithubOwner(projectId);
    this.requireConnected(projectId, repo);
    return this.issueView(repo, this.issueIntake.get(repo) ?? { enabled: false, label: DEFAULT_LABEL });
  }

  async setGithubIssueIntake(projectId: string, repo: string, enabled: boolean, label: string): Promise<GithubIssueIntake> {
    this.requireGithubOwner(projectId);
    this.requireConnected(projectId, repo);
    if (enabled && this.issuesPermission.get(repo) === "missing") {
      throw new ApiError("github_issues_permission_missing", "The GitHub App installation has no Issues write permission yet.", 412);
    }
    const next = { enabled, label: label.trim() || DEFAULT_LABEL };
    this.issueIntake.set(repo, next);
    return this.issueView(repo, next);
  }

  private requireConnected(projectId: string, repo: string): void {
    if (!this.githubConnected(projectId).some((r) => r.repo === repo)) {
      throw new ApiError("github_repository_not_connected", `"${repo}" does not feed this project`, 404);
    }
  }
}
