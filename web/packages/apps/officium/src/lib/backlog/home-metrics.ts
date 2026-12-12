import { apiFetch } from "@javadaba/sdk/platform";
import { getBacklogRepository } from "./get-repository";
import { isFinished } from "./link-lists";
import { usesMemoryBackend } from "./backend-scope";

/**
 * What the projects home measures across projects and per project (Off-Home, "A dashboard, not a list"), served by
 * `GET /metrics/home` and `GET /projects/glance` (card://JAVA-1927). A figure the server could not measure is
 * `null`, and the page draws only what it was given: never a number nobody measured.
 */

/** Measurements across projects. Null means the backend has no measurement. */
export interface HomeFigures {
  /** Cards delivered in the last seven days, and the seven days before for the delta. */
  doneThisWeek: number | null;
  doneLastWeek: number | null;
  /** Median days from a card's first Doing to its delivery, over the last 30 days. */
  cycleTimeDays: number | null;
  /** Share of this week's deliveries made by agents, 0..100. */
  agentShare: number | null;
  /** Hours logged in the active sprints, all projects. */
  hoursThisSprint: number | null;
  waitingOnYou: number | null;
}

/** A project's tile glance: the sprint's progress, and what is in progress and in review. */
export interface ProjectGlance {
  /** 0..100, null with no active sprint. */
  sprintPercent: number | null;
  working: number;
  doing: number;
  review: number;
}

async function get<T>(path: string): Promise<T> {
  const res = await apiFetch(`/api/officium/v1${path}`);
  if (!res.ok) throw new Error(`${path} answered ${res.status}`);
  return (await res.json()) as T;
}

/** The demo measures no history, so it has no figures to show; its tiles are computed from its own cards. */
const NO_FIGURES: HomeFigures = { doneThisWeek: null, doneLastWeek: null, cycleTimeDays: null, agentShare: null, hoursThisSprint: null, waitingOnYou: null };

export async function loadHomeFigures(): Promise<HomeFigures> {
  return usesMemoryBackend() ? NO_FIGURES : get<HomeFigures>("/metrics/home");
}

async function memoryGlance(projectId: string): Promise<ProjectGlance> {
  const repository = getBacklogRepository();
  const [page, active] = await Promise.all([repository.listCards(projectId), repository.listSprints(projectId, "active")]);
  const inSprint = page.items.filter((c) => c.sprintId === active[0]?.id);
  const percent = active.length === 0 || inSprint.length === 0 ? null : Math.round((100 * inSprint.filter((c) => isFinished(c.status)).length) / inSprint.length);
  return {
    sprintPercent: percent,
    working: page.items.filter((c) => c.runState === "running").length,
    doing: page.items.filter((c) => c.status === "doing").length,
    review: page.items.filter((c) => c.status === "review").length,
  };
}

/** By project id; a project missing from the answer is "not served" and its tile shows its name, key and update only. */
export async function loadProjectGlances(projectIds: readonly string[]): Promise<Record<string, ProjectGlance>> {
  if (!usesMemoryBackend()) return get<Record<string, ProjectGlance>>("/projects/glance");
  const glances = await Promise.all(projectIds.map(memoryGlance));
  return Object.fromEntries(projectIds.map((id, i) => [id, glances[i]]));
}
