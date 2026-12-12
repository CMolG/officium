// The tab's twin of `PrecedenceService.importTemplate` and of the preview (JAVA-2003), for the memory build (the demo and the
// e2e suite). It applies the server's order: owner 403, template 404, placeholder missing 422, version conflict, then the
// validation of the merged list: unknown epic, name taken, more than twenty.
import { ApiError } from "../backlog/api-error";
import { getSharedBacklogRepository } from "../backlog/memory-repository";
import type { Card, WriteResult } from "../backlog/types";
import { everyCard, isOpen, memoryGetPrecedence, memoryPrecedenceOf, memoryStoreRules, ruleMatches } from "./memory-precedence";
import { MAX_PRECEDENCE_RULES, type PrecedenceList, type PrecedencePreview, type PrecedenceRule } from "./precedence";
import { fillTemplate, normalizeTemplate, TOKEN, type ImportInput, type PrecedenceTemplate } from "./precedence-templates";

const SAMPLE = 5;
const same = (a: string, b: string) => a.toLowerCase() === b.toLowerCase();

const TEMPLATES = [
  {
    presetKey: "officium",
    presetVersion: "1.6.0",
    id: "release-train",
    title: "Release train",
    description: "The epic that ships next outranks the rest of the backlog and its cards join the active sprint.",
    placeholders: [{ key: "RELEASE_EPIC", label: "Key or label of the epic that ships next" }],
    rules: [
      {
        name: "Next release",
        reason: "The release on the train ships on its date: its cards come before everything else.",
        match: { epics: [TOKEN("RELEASE_EPIC")] },
        defaults: { priority: "high" as const, sprint: "join" as const },
      },
    ],
  },
  {
    presetKey: "officium",
    presetVersion: "1.6.0",
    id: "compliance-first",
    title: "Compliance first, for every client whose contract names a security review",
    description: "Security cards and cards touching personal data come first, then a client's epic.",
    placeholders: [{ key: "CLIENT_EPIC", label: "Key or label of the client's epic" }],
    rules: [
      { name: "Security", reason: "A security card is never waiting behind feature work.", match: { categories: ["security" as const] }, defaults: { priority: "superHigh" as const } },
      {
        name: "Personal data",
        reason: "A card that touches auth, permissions or personal data is reviewed and shipped first.",
        match: { signals: ["touches-auth-permissions-or-personal-data" as const] },
        defaults: { priority: "high" as const },
      },
      {
        name: "Client commitment",
        reason: "A client's epic has a promise attached: its cards come before the rest.",
        match: { epics: [TOKEN("CLIENT_EPIC")] },
        defaults: { priority: "high" as const, sprint: "join" as const },
      },
    ],
  },
];

let loadsToFail = 0;
/** A spec makes the next `times` loads of the template list fail, so the error state and its retry can be reached. */
export const memoryFailTemplateLoads = (times: number) => {
  loadsToFail = times;
};

export async function memoryListTemplates(_projectId: string): Promise<PrecedenceTemplate[]> {
  if (loadsToFail > 0) {
    loadsToFail -= 1;
    throw new Error("The templates failed to load on purpose (simulateTemplateLoadFailure).");
  }
  return TEMPLATES.map((t) => normalizeTemplate(t));
}

/** An epic the project knows: an epic card's key, a label an epic card carries as a tag, or the epic a card names (the demo's seed has labels only). */
const knownEpic = (label: string, cards: Card[]) =>
  cards.some((c) => (c.epic !== null && same(c.epic, label)) || (c.category === "epic" && (same(c.key, label) || c.tags.some((t) => same(t, label)))));

const refuse = (code: string, message: string, status: number, ruleIndex: number, field: string) =>
  new ApiError(code, message, status, { error: code, message, ruleIndex, field });

/** The preview of one rule: the open cards it matches, a sample of their keys, and the unknown-epic refusal. */
export async function memoryPreviewRule(projectId: string, rule: PrecedenceRule): Promise<PrecedencePreview> {
  const all = await everyCard(projectId);
  const refusals = rule.match.epics
    .filter((label) => !knownEpic(label, all))
    .map((label) => ({ code: "precedence_epic_unknown", index: 0, field: "match.epics", message: `No epic is called ${label} in this project.` }));
  const caught = all.filter((card) => isOpen(card) && ruleMatches(rule, card, all)).sort((a, b) => a.number - b.number);
  return { openMatches: caught.length, sampleKeys: caught.slice(0, SAMPLE).map((c) => c.key), refusals };
}

export async function memoryImportTemplate(projectId: string, input: ImportInput): Promise<WriteResult<PrecedenceList>> {
  const project = await getSharedBacklogRepository().getProject(projectId);
  if (project?.role !== "owner") throw new ApiError("forbidden", "Only a project owner can change the precedence rules", 403);
  const template = TEMPLATES.map((t) => normalizeTemplate(t)).find((t) => t.presetKey === input.presetKey && t.id === input.templateId);
  if (!template) throw new ApiError("precedence_template_not_found", "That template is no longer offered", 404);
  const missing = template.placeholders.find((p) => !input.values[p.key]?.trim());
  if (missing) throw new ApiError("precedence_placeholder_missing", `${missing.key} needs a value`, 422);
  const current = memoryPrecedenceOf(projectId);
  if (current.version !== input.expectedVersion) {
    return { error: "version_conflict", message: "The precedence rules changed since you last read them", current: await memoryGetPrecedence(projectId) };
  }
  const added = fillTemplate(template, input.values);
  const merged = [...current.rules, ...added];
  const all = await everyCard(projectId);
  const names = new Set<string>();
  for (const [index, rule] of merged.entries()) {
    const unknown = rule.match.epics.find((label) => !knownEpic(label, all));
    if (unknown) throw refuse("precedence_epic_unknown", `No epic is called ${unknown} in this project.`, 422, index, "match.epics");
    if (names.has(rule.name.toLowerCase())) throw refuse("precedence_name_taken", `A rule is already called ${rule.name}.`, 422, index, "name");
    names.add(rule.name.toLowerCase());
  }
  if (merged.length > MAX_PRECEDENCE_RULES) throw refuse("precedence_limit", `A project holds at most ${MAX_PRECEDENCE_RULES} rules.`, 422, MAX_PRECEDENCE_RULES, "rules");
  memoryStoreRules(projectId, merged);
  return memoryGetPrecedence(projectId);
}
