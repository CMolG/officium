"use client";

import { usePathname, useRouter, useSearchParams } from "@javadaba/ui/navigation";
import { Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import { snapshotIdOf, type ControlBranch } from "../../lib/systema/control-branches";

/** The `?snapshot=` choice every Systema view shares: it lives in the address, so a reload keeps it. */
export function SnapshotSelector({ branches }: { branches: ControlBranch[] }) {
  const copy = useCopy().systema.controlBranches;
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  const current = params.get("snapshot") ?? "";
  const options = branches.flatMap((b) => {
    const id = snapshotIdOf(b);
    return id ? [{ id, label: b.name }] : [];
  });
  const choose = (id: string) => {
    const next = new URLSearchParams(params.toString());
    if (id) next.set("snapshot", id);
    else next.delete("snapshot");
    const query = next.toString();
    router.replace(query ? `${pathname}?${query}` : pathname);
  };
  return (
    <label className="flex flex-row flex-wrap items-center gap-2">
      <Text className="text-sm">{copy.snapshot}</Text>
      <select
        value={current}
        onChange={(e) => choose(e.target.value)}
        className="min-h-11 min-w-0 max-w-full rounded-md border border-[color:var(--jd-line)] bg-transparent px-2 text-sm"
      >
        <option value="">{copy.allBaselines}</option>
        {options.map((o) => (
          <option key={o.id} value={o.id}>
            {o.label}
          </option>
        ))}
      </select>
    </label>
  );
}
