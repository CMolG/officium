import type { getSharedBacklogRepository } from "./memory-repository";
import type { OfficiumMockHooks } from "./mock-test-hooks";

/** The spend-cap side of the mock hooks (JAVA-2157), apart so `installMockTestHooks` stays under the function bar. */
export function spendCapMockHooks(
  repository: ReturnType<typeof getSharedBacklogRepository>,
): Pick<OfficiumMockHooks, "simulateSpendCapStop" | "simulateSpendCapsOn"> {
  return {
    simulateSpendCapStop: (cardKey, spent, cap) => repository.openSpendCapStop(cardKey, spent, cap),
    async simulateSpendCapsOn(projectId, defaults) {
      const current = await repository.getSpendCaps(projectId);
      await repository.setSpendCaps(projectId, { expectedVersion: current.version, enabled: true, unit: "usd", defaults });
    },
  };
}
