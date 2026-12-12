import { Text } from "@javadaba/ui";

import { coverage, findingsOf } from "../../lib/system-design/lenses";
import type { SystemNode } from "../../lib/system-design/types";
import type { MapDetail } from "./MapStage";

function section(title: string, children: React.ReactNode) {
  return (
    <section key={title} className="flex flex-col gap-1">
      <Text as="h3" size="xs" className="font-bold uppercase tracking-wider text-[color:var(--jd-muted)]">
        {title}
      </Text>
      <Text as="p" className="text-sm">
        {children}
      </Text>
    </section>
  );
}

/** What the snapshot knows of a node: path, coupling, change, coverage and findings. An empty section says so in words. */
export function NodeDetail({ node, detail }: { node: SystemNode; detail: MapDetail }) {
  const meta = detail.meta[node.id];
  const findings = findingsOf(meta?.path, detail.findings);
  const cov = coverage(null, node.id);
  return (
    <div data-testid="node-detail" className="flex flex-col gap-4">
      {section("Path", meta?.path ?? "Not recorded in this snapshot.")}
      {section("Coupling", meta ? `${meta.fanIn} afferent (used by), ${meta.fanOut} efferent (uses).` : "Not recorded in this snapshot.")}
      {section("Change", detail.changedNodes.has(node.id) ? "Changed in this branch." : "Unchanged against the baseline.")}
      {section("Coverage", cov.state === "measured" ? `${cov.line}% of lines.` : "Not measured yet.")}
      {section("Findings", findings.length === 0 ? "No findings under this path." : findings.map((f) => f.title).join("; "))}
    </div>
  );
}
