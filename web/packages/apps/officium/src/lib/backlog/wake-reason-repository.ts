import type { WakeReasonSettings } from "../configuration/wake-reasons";

/** The board's read of a project's wake reasons (JAVA-2870): through the port, so a tab-only project never reaches `fetch`. */
export interface WakeReasonRepository {
  getWakeReasons(projectId: string): Promise<WakeReasonSettings>;
}
