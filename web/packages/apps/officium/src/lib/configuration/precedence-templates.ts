import { ApiError } from "../backlog/api-error";
import type { WriteResult } from "../backlog/types";
import { memoryImportTemplate, memoryListTemplates } from "./memory-precedence-templates";
import type { PrecedenceList, PrecedenceRule } from "./precedence";
import { MEMORY_BACKEND, projectRequest, projectWrite } from "./project-api";

/** `GET /projects/{id}/precedence/templates` (JAVA-1692): a template a market preset offers, its rules still carrying `{{KEY}}` tokens. */
export interface PrecedenceTemplate {
  presetKey: string;
  presetVersion: string;
  id: string;
  title: string;
  description: string;
  placeholders: { key: string; label: string }[];
  rules: PrecedenceRule[];
}

/** A template rule as the wire has it: facets and defaults may be omitted. */
interface WireRule {
  name: string;
  reason: string;
  match?: Partial<PrecedenceRule["match"]>;
  defaults?: Partial<PrecedenceRule["defaults"]>;
}
type WireTemplate = Omit<PrecedenceTemplate, "rules"> & { rules: WireRule[] };

export const TOKEN = (key: string) => `{{${key}}}`;

/** A template rule in the full shape every rule has: omitted facets are empty, an omitted priority is none, an omitted sprint is "none". */
export function normalizeRule(rule: WireRule): PrecedenceRule {
  const { epics = [], tags = [], categories = [], signals = [] } = rule.match ?? {};
  return {
    id: null,
    name: rule.name,
    reason: rule.reason,
    match: { epics, tags, categories, signals },
    defaults: { priority: rule.defaults?.priority ?? null, sprint: rule.defaults?.sprint ?? "none" },
  };
}

export const normalizeTemplate = (wire: WireTemplate): PrecedenceTemplate => ({ ...wire, rules: wire.rules.map(normalizeRule) });

/** The rule with every `{{KEY}}` of its epics and tags replaced by the typed value; an empty value leaves the token in place. */
export function fillRule(rule: PrecedenceRule, values: Record<string, string>): PrecedenceRule {
  const fill = (text: string) => text.replace(/\{\{([A-Z0-9_]+)\}\}/g, (token, key: string) => (values[key]?.trim() ? values[key]!.trim() : token));
  return { ...rule, match: { ...rule.match, epics: rule.match.epics.map(fill), tags: rule.match.tags.map(fill) } };
}

export const fillTemplate = (template: PrecedenceTemplate, values: Record<string, string>): PrecedenceRule[] =>
  template.rules.map((rule) => fillRule(rule, values));

/** True while a rule still names a placeholder nobody filled. */
export const isUnfilled = (rule: PrecedenceRule) => [...rule.match.epics, ...rule.match.tags].some((v) => /\{\{[A-Z0-9_]+\}\}/.test(v));

/** The placeholder keys a template rule's epics feed from. */
export const epicKeysOf = (rule: PrecedenceRule): string[] =>
  rule.match.epics.flatMap((v) => [...v.matchAll(/\{\{([A-Z0-9_]+)\}\}/g)].map((m) => m[1]!));

/** Where the page shows a refusal of the import (JAVA-2003 decision 5). */
export type RefusalTarget =
  | { kind: "field"; key: string; message: string }
  | { kind: "rule"; index: number; message: string }
  | { kind: "limit"; message: string }
  | { kind: "gone" }
  | { kind: "forbidden" }
  | { kind: "general"; message: string };

/**
 * Places the import's one refusal. `ruleIndex` counts in the MERGED list (the saved rules first, then the template's), so the
 * template rule is `ruleIndex - savedCount`. An unknown epic goes under the field that feeds that rule's epics; the rest of
 * a rule's own refusals under the rule's row.
 */
export function refusalTarget(error: unknown, savedCount: number, template: PrecedenceTemplate): RefusalTarget {
  if (!(error instanceof ApiError)) return { kind: "general", message: error instanceof Error ? error.message : "Couldn't add the rules." };
  const body = (error.body ?? {}) as { ruleIndex?: number; field?: string };
  const at = typeof body.ruleIndex === "number" ? body.ruleIndex - savedCount : -1;
  const rule = at >= 0 ? template.rules[at] : undefined;
  if (error.status === 403) return { kind: "forbidden" };
  if (error.code === "precedence_template_not_found") return { kind: "gone" };
  if (error.code === "precedence_limit") return { kind: "limit", message: error.message };
  if (error.code === "precedence_placeholder_missing") {
    const key = template.placeholders.find((p) => error.message.includes(p.key))?.key ?? template.placeholders[0]?.key;
    return key ? { kind: "field", key, message: error.message } : { kind: "general", message: error.message };
  }
  if (error.code === "precedence_epic_unknown" && rule) {
    const key = epicKeysOf(rule)[0];
    if (key) return { kind: "field", key, message: error.message };
  }
  if (rule) return { kind: "rule", index: at, message: error.message };
  return { kind: "general", message: error.message };
}

const base = (projectId: string) => `/projects/${projectId}/precedence/templates`;

export async function listPrecedenceTemplates(projectId: string): Promise<PrecedenceTemplate[]> {
  if (MEMORY_BACKEND) return memoryListTemplates(projectId);
  const answer = await projectRequest<{ templates: WireTemplate[] }>(base(projectId));
  return answer.templates.map(normalizeTemplate);
}

export interface ImportInput {
  expectedVersion: number;
  presetKey: string;
  templateId: string;
  values: Record<string, string>;
}

/** Appends the template's rules to the saved list under its version; answers the whole new list, or the stale one as a `WriteResult`. */
export async function importPrecedenceTemplate(projectId: string, input: ImportInput): Promise<WriteResult<PrecedenceList>> {
  if (MEMORY_BACKEND) return memoryImportTemplate(projectId, input);
  return projectWrite<PrecedenceList>(`${base(projectId)}/import`, { method: "POST", body: JSON.stringify(input) });
}
