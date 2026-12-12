// The GitHub issues lane of a connected repository (card://JAVA-2158): off until the owner turns it on.

/** A repository's switch: the label that makes an issue a card, and whether labeling does anything. */
export interface GithubIssueIntake {
  enabled: boolean;
  label: string;
  /** What the App installation granted for Issues: `unknown` until GitHub has reported. */
  issuesPermission: "granted" | "missing" | "unknown";
  /** Where the installation owner approves the Issues permission; set only while it is `missing`. */
  approvalUrl: string | null;
}

export interface GithubIssueRepository {
  /**  when the repository does not feed the project. */
  getGithubIssueIntake(projectId: string, repo: string): Promise<GithubIssueIntake>;
  /** Owner only (, thrown). A blank label keeps the default. */
  setGithubIssueIntake(projectId: string, repo: string, enabled: boolean, label: string): Promise<GithubIssueIntake>;
}
