import { ListRow, Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import type { ControlBranch } from "../../lib/systema/control-branches";
import type { ListStatus, Listing, RunResult } from "../../lib/systema/sweep-requests";
import { BaselineLine } from "./BaselineLine";
import { RunSweepButton } from "./RunSweepButton";
import { VerdictLine } from "./VerdictLine";

export type BranchSweeps = { listing: Listing; status: ListStatus; retry: () => void; canEdit: boolean; run: (branch: string) => Promise<RunResult> };

export function BranchList({ title, branches, systemaBase, sweeps }: { title: string; branches: ControlBranch[]; systemaBase: string; sweeps?: BranchSweeps }) {
  const copy = useCopy().systema.controlBranches;
  if (branches.length === 0) return null;
  return (
    <section className="flex flex-col gap-2" aria-label={title}>
      <h2 className="text-base font-semibold">{title}</h2>
      <ul className="m-0 flex list-none flex-col gap-2 p-0">
        {branches.map((branch) => (
          <li key={branch.name} data-testid="control-branch" className="min-w-0">
            <ListRow className="min-w-0 flex-col items-start gap-0.5">
              <Text className="min-w-0 max-w-full break-words [overflow-wrap:anywhere] text-sm font-semibold">{branch.name}</Text>
              <Text className="text-sm" data-testid="branch-status">
                {copy.status[branch.status]}
              </Text>
              <Text className="text-sm text-[color:var(--jd-muted)]">{copy.from(branch.baseRef, branch.openedAt.slice(0, 10))}</Text>
              <BaselineLine baseline={branch.baseline} />
              <VerdictLine sweep={branch.sweep} systemaBase={systemaBase} />
              {sweeps && branch.status === "OPEN" && <RunSweepButton branch={branch.name} listing={sweeps.listing} status={sweeps.status} retry={sweeps.retry} canEdit={sweeps.canEdit} run={sweeps.run} />}
            </ListRow>
          </li>
        ))}
      </ul>
    </section>
  );
}
