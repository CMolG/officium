import { memoryWakeReasons } from "../../configuration/wake-reason-names";
import type { WakeReasonSettings } from "../../configuration/wake-reasons";
import { MemoryGithubIssues } from "./github-issues";

/** The tab's own wake-reason list (JAVA-2870): a read that never leaves the page. */
export class MemoryWakeReasons extends MemoryGithubIssues {
  async getWakeReasons(projectId: string): Promise<WakeReasonSettings> {
    await this.holds.get("getWakeReasons")?.promise;
    this.count("getWakeReasons");
    return memoryWakeReasons(projectId);
  }
}
