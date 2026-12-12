import type { GithubRepository } from "../../lib/backlog/types";
import { GithubIssueLane } from "./GithubIssueLane";

/** The issues lane of every connected repository (card://JAVA-2158); nothing when none is connected. */
export function GithubIssuesSection({ projectId, repos }: { projectId: string; repos: GithubRepository[] }) {
  if (repos.length === 0) return null;
  return (
    <section className="flex flex-col gap-2" aria-label="Issues">
      <h3 className="text-xs font-bold uppercase tracking-widest text-[color:var(--jd-muted)]">Issues</h3>
      {repos.map((r) => (
        <GithubIssueLane key={r.repo} projectId={projectId} repo={r.repo} />
      ))}
    </section>
  );
}
