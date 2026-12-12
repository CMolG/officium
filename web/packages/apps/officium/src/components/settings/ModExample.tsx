"use client";

import { Text } from "@javadaba/ui";

import { rulesOf } from "../../lib/backlog/role-mods";
import { DEFAULT_ROLE_MATRIX, roleLabel } from "../../lib/backlog/role-config";
import { modExample, specimenForCategory, walkOf } from "../../lib/backlog/role-eligibility";
import type { ModSummary } from "../../lib/backlog/mod-types";
import { SPECIMENS } from "../../lib/study/specimens";
import { useCopy } from "../../lib/i18n/use-copy";
import { StudyExample } from "./StudyExample";

const listFormat = (items: string[]) => new Intl.ListFormat("en", { type: "conjunction" }).format(items);

/**
 * A mod's worked example (JAVA-1628): a mod a role requires is shown on that role's path in a real card; any other is
 * shown the way a work profile mounts it on a bug. One sentence says which, and the card below proves it.
 */
export function ModExample({ mod }: { mod: ModSummary }) {
  const study = useCopy().study;
  const example = modExample(SPECIMENS, mod.modId, rulesOf([mod]), DEFAULT_ROLE_MATRIX);
  const bugRoles = walkOf(specimenForCategory(SPECIMENS, "bug", null)!, DEFAULT_ROLE_MATRIX).find((p) => p.phase === "action")?.roles ?? [];
  const lead =
    example.kind === "required"
      ? study.example.required(listFormat(example.roles.map(roleLabel)), study.phase[example.phase])
      : study.example.mounted(listFormat(bugRoles.map(roleLabel)));
  return (
    <StudyExample
      id="mod-example"
      specimen={example.specimen}
      marked={example.kind === "required" ? example.roles[0] : null}
      lead={<Text as="p" className="max-w-[62ch] text-base">{lead}</Text>}
    />
  );
}
