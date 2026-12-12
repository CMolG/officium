import { memoryPrecedenceOf, memoryPrecedenceWrittenElsewhere } from "../configuration/memory-precedence";
import { memoryFailTemplateLoads } from "../configuration/memory-precedence-templates";
import { getSharedBacklogRepository } from "./memory-repository";

/** The precedence rules list, played by a spec (card://JAVA-1819), apart so `mock-test-hooks.ts` stays under its bar. */
export interface PrecedenceRulesMockHooks {
  /** Another owner saves these rules (ids assigned when missing): the version moves, so this tab's next apply is stale. */
  simulatePrecedenceWrite: typeof memoryPrecedenceWrittenElsewhere;
  /** The rules and version the twin holds for the project. */
  precedenceOf: typeof memoryPrecedenceOf;
  /** The next `times` loads of the template list fail (card://JAVA-2003). */
  simulateTemplateLoadFailure: typeof memoryFailTemplateLoads;
  /** Starts the project's planned sprint, as an owner would; answers its name. The demo seeds none active. */
  simulateActiveSprint(projectId: string): Promise<string>;
}

async function startPlannedSprint(projectId: string): Promise<string> {
  const repository = getSharedBacklogRepository();
  const planned = (await repository.listSprints(projectId, "planned"))[0];
  if (!planned) throw new Error("no planned sprint to start");
  await repository.startSprint(projectId, planned.id, { expectedVersion: planned.version });
  return planned.name;
}

export const precedenceRulesMockHooks = (): PrecedenceRulesMockHooks => ({
  simulatePrecedenceWrite: memoryPrecedenceWrittenElsewhere,
  precedenceOf: memoryPrecedenceOf,
  simulateTemplateLoadFailure: memoryFailTemplateLoads,
  simulateActiveSprint: startPlannedSprint,
});
