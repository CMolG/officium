// The tab's twin of `PrecedenceService` (JAVA-1819), for the memory build (the demo and the e2e suite): one rule list per
// project, versioned from 0, and the server's population rule for a `join` rule's backfill: an open, non-epic card outside
// the active sprint whose FIRST matching rule (in list order) is the rule asked about.
import { ApiError } from "../backlog/api-error";
import { getSharedBacklogRepository } from "../backlog/memory-repository";
import type { Card, WriteResult } from "../backlog/types";
import type { PrecedenceList, PrecedenceRule } from "./precedence";
import type { BackfillApplied, BackfillCard, BackfillPreview } from "./precedence-backfill";

const lists = new Map<string, { rules: PrecedenceRule[]; version: number }>();
let counter = 0;

const stored = (projectId: string) => lists.get(projectId) ?? { rules: [], version: 0 };
export const isOpen =(card: Card) => card.category !== "epic" && !["deploy", "done", "rejected"].includes(card.status);
const same = (a: string, b: string) => a.toLowerCase() === b.toLowerCase();
const identified = (rules: PrecedenceRule[]) => rules.map((rule) => ({ ...rule, id: rule.id ?? `rule-${++counter}` }));

/** `PrecedenceRules.matches`: every facet the rule names must hold (any of its values); a rule that names none matches nothing. */
export function ruleMatches(rule: PrecedenceRule, card: Card, cards: Card[]): boolean {
  const { epics, tags, categories, signals } = rule.match;
  if (epics.length + tags.length + categories.length + signals.length === 0 || card.category === "epic") return false;
  const epicOk = (label: string) => {
    if (card.epic !== null && same(card.epic, label)) return true;
    const carriers = cards.filter((c) => c.category === "epic" && c.tags.some((t) => same(t, label)));
    return carriers.length === 1 && card.epic !== null && same(card.epic, carriers[0]!.key);
  };
  return (
    (epics.length === 0 || epics.some(epicOk)) &&
    (tags.length === 0 || tags.some((t) => card.tags.some((have) => same(have, t)))) &&
    (categories.length === 0 || (card.category !== null && categories.includes(card.category))) &&
    (signals.length === 0 || signals.some((s) => card.signals.includes(s)))
  );
}

export async function everyCard(projectId: string): Promise<Card[]> {
  const repository = getSharedBacklogRepository();
  const all: Card[] = [];
  let cursor: string | undefined;
  do {
    const page = await repository.listCards(projectId, { cursor, limit: 200 });
    all.push(...page.items);
    cursor = page.nextCursor ?? undefined;
  } while (cursor);
  return all;
}

const firstRuleOf = (rules: PrecedenceRule[], card: Card, cards: Card[]) => rules.findIndex((rule) => ruleMatches(rule, card, cards));

export async function memoryGetPrecedence(projectId: string): Promise<PrecedenceList> {
  const { rules, version } = stored(projectId);
  const all = await everyCard(projectId);
  const open = all.filter(isOpen);
  return {
    rules: rules.map((rule, at) => ({ rule, openMatches: open.filter((card) => firstRuleOf(rules, card, all) === at).length, dormant: false })),
    version,
    updatedAt: null,
  };
}

export async function memorySetPrecedence(projectId: string, input: { expectedVersion: number; rules: PrecedenceRule[] }): Promise<WriteResult<PrecedenceList>> {
  const project = await getSharedBacklogRepository().getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can change the precedence rules", 403);
  const current = stored(projectId);
  if (current.version !== input.expectedVersion) {
    return { error: "version_conflict", message: "The precedence rules changed since you last read them", current: await memoryGetPrecedence(projectId) };
  }
  lists.set(projectId, { rules: identified(input.rules), version: current.version + 1 });
  return memoryGetPrecedence(projectId);
}

/** The test hook's lever: another owner saving these rules, so the next write of this tab is stale. */
export function memoryPrecedenceWrittenElsewhere(projectId: string, rules: PrecedenceRule[]): { rules: PrecedenceRule[]; version: number } {
  const next = { rules: identified(rules), version: stored(projectId).version + 1 };
  lists.set(projectId, next);
  return next;
}

export const memoryPrecedenceOf = stored;

/** Saves the list under the next version (the template import's write); rules without an id get one. */
export function memoryStoreRules(projectId: string, rules: PrecedenceRule[]): void {
  lists.set(projectId, { rules: identified(rules), version: stored(projectId).version + 1 });
}

/** The server's order: no rule 404, not a `join` rule 422, no active sprint 409 (told apart from `version_conflict` by its code). */
async function plan(projectId: string, ruleId: string) {
  const { rules, version } = stored(projectId);
  const at = rules.findIndex((rule) => rule.id === ruleId);
  if (at < 0) throw new ApiError("precedence_rule_not_found", "That rule does not exist", 404);
  const rule = rules[at]!;
  if (rule.defaults.sprint !== "join") throw new ApiError("precedence_rule_not_join", "That rule does not bring cards into the sprint", 422);
  const sprints = await getSharedBacklogRepository().listSprints(projectId);
  const active = sprints.find((s) => s.state === "active");
  if (!active) throw new ApiError("precedence_no_active_sprint", "There is no active sprint to bring cards into", 409);
  const all = await everyCard(projectId);
  const names = new Map(sprints.map((s) => [s.id, s.name]));
  const caught = all
    .filter((card) => isOpen(card) && card.sprintId !== active.id && firstRuleOf(rules, card, all) === at)
    .sort((a, b) => a.number - b.number);
  return { rule, version, active, caught, names };
}

export async function memoryPreviewBackfill(projectId: string, ruleId: string): Promise<BackfillPreview> {
  const { rule, version, active, caught, names } = await plan(projectId, ruleId);
  const cards: BackfillCard[] = caught.map((c) => ({
    key: c.key,
    title: c.title,
    status: c.status,
    priority: c.priority,
    sprint: c.sprintId ? (names.get(c.sprintId) ?? null) : null,
  }));
  return { ruleId, ruleName: rule.name, version, sprint: { id: active.id, name: active.name }, count: cards.length, cards };
}

export async function memoryApplyBackfill(projectId: string, ruleId: string, expectedVersion: number): Promise<WriteResult<BackfillApplied>> {
  const repository = getSharedBacklogRepository();
  const project = await repository.getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can bring cards into the sprint", 403);
  const { rule, version, active, caught } = await plan(projectId, ruleId);
  if (version !== expectedVersion) {
    return {
      error: "version_conflict",
      message: "The precedence rules changed since you last read them",
      current: { ruleId, ruleName: rule.name, version, sprint: { id: active.id, name: active.name }, moved: [] },
    };
  }
  const moved: string[] = [];
  for (const card of caught) {
    const result = await repository.setCardSprint(projectId, card.id, { expectedVersion: card.version, sprintId: active.id, position: Number.MAX_SAFE_INTEGER });
    if (!("error" in result)) moved.push(card.key);
  }
  return { ruleId, ruleName: rule.name, version, sprint: { id: active.id, name: active.name }, moved };
}
