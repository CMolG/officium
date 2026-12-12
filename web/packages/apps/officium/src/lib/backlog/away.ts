import { apiFetch } from "@javadaba/sdk/platform";
import { todayISO } from "./format";
import { getMemoryBacklogRepository } from "./get-repository";
import { usesMemoryBackend } from "./backend-scope";

/**
 * Away mode and what the projects home says about it (card://JAVA-2394, Off-Home 9.04): served by
 * `/me/away`, `/me/away/summary` and `/me/leaving-next`. The demo uses its tab's own away period and board history.
 */

export interface AwayStatus {
  /** The date the person is back (YYYY-MM-DD), null when not away. */
  until: string | null;
  since: string | null;
}

/** What the board recorded while the person was away; shown once. */
export interface AwaySummary {
  delivered: number;
  deliveredByAgents: number;
  waitingOnYou: number;
  waitingForReview: number;
}

/** One dated thing that exists: a planned or active sprint's end. */
export interface Leaving {
  kind: string;
  projectId: string;
  projectName: string;
  title: string;
  date: string;
  state: "active" | "planned";
  sprintId: string;
}

const BASE = "/api/officium/v1/me";

async function call<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await apiFetch(`${BASE}${path}`, init);
  if (!res.ok) throw new Error(`${path} answered ${res.status}`);
  return (await res.json()) as T;
}

const notAway: AwayStatus = { until: null, since: null };
const memoryPeriods = new WeakMap<ReturnType<typeof getMemoryBacklogRepository>, { status: { until: string; since: string }; endedAt: string | null }>();

export async function loadAway(): Promise<AwayStatus> {
  if (!usesMemoryBackend()) return call<AwayStatus>("/away");
  const period = memoryPeriods.get(getMemoryBacklogRepository());
  return period?.status.until && !period.endedAt && period.status.until > todayISO() ? period.status : notAway;
}

export async function setAway(until: string): Promise<AwayStatus> {
  if (usesMemoryBackend()) {
    if (until <= todayISO()) throw new Error("Choose a return date after today.");
    const status = { until, since: new Date().toISOString() };
    memoryPeriods.set(getMemoryBacklogRepository(), { status, endedAt: null });
    return status;
  }
  return call<AwayStatus>("/away", { method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ until }) });
}

export async function clearAway(): Promise<AwayStatus> {
  if (usesMemoryBackend()) {
    const period = memoryPeriods.get(getMemoryBacklogRepository());
    if (period) period.endedAt ??= new Date().toISOString();
    return notAway;
  }
  return call<AwayStatus>("/away", { method: "DELETE" });
}

/** The return note, or null when none is owed. Reading it marks it seen: ask once per visit. */
export async function loadAwaySummary(): Promise<AwaySummary | null> {
  if (usesMemoryBackend()) {
    const repository = getMemoryBacklogRepository();
    const period = memoryPeriods.get(repository);
    if (!period || (!period.endedAt && period.status.until > todayISO())) return null;
    const plannedEnd = `${period.status.until}T00:00:00.000Z`;
    const end = period.endedAt && period.endedAt < plannedEnd ? period.endedAt : plannedEnd;
    const summary = repository.summarizeAway(period.status.since, end);
    memoryPeriods.delete(repository);
    return summary;
  }
  const res = await apiFetch(`${BASE}/away/summary`);
  if (res.status === 204) return null;
  if (!res.ok) throw new Error(`/away/summary answered ${res.status}`);
  return (await res.json()) as AwaySummary;
}

export async function loadLeavingNext(): Promise<Leaving[]> {
  if (!usesMemoryBackend()) return call<Leaving[]>("/leaving-next");
  const repository = getMemoryBacklogRepository();
  const projects = await repository.listProjects({ archived: false });
  const today = todayISO();
  const lists = await Promise.all(
    projects.map(async (p) => {
      const sprints = await repository.listSprints(p.id);
      return sprints.flatMap((sprint): Leaving[] => {
        const date = sprint.endDate?.slice(0, 10);
        if (!date || date < today || sprint.state === "closed") return [];
        return [{ kind: "sprint-end", projectId: p.id, projectName: p.name, title: sprint.name, date, state: sprint.state, sprintId: sprint.id }];
      });
    }),
  );
  return lists.flat().sort((a, b) =>
    a.date.localeCompare(b.date) || a.projectName.localeCompare(b.projectName) ||
    a.title.localeCompare(b.title) || a.projectId.localeCompare(b.projectId),
  );
}
