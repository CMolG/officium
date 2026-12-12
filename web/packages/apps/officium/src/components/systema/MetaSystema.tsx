"use client";

import { useRef, useState } from "react";
import { Button, Input, Panel, Text } from "@javadaba/ui";
import { useCopy } from "../../lib/i18n/use-copy";
import { compareIncrement } from "../../lib/systema/increment";

const format = (n: number) => n.toLocaleString("en-US", { maximumFractionDigits: 2 });

export function MetaSystema({ projectId }: { projectId: string }) {
  const { increment: t, observatory: { notMeasured } } = useCopy().systema;
  const file = useRef<HTMLInputElement>(null);
  const [report, setReport] = useState<ReturnType<typeof compareIncrement> | null>(null);
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);

  async function load(data: File) {
    setPending(true);
    setError("");
    setReport(null);
    try {
      if (data.size >= 1_000_000) throw Error(t.size);
      const input: unknown = JSON.parse(await data.text());
      setReport(compareIncrement(input, projectId));
    } catch (e) {
      setError(e instanceof Error && !(e instanceof SyntaxError) ? e.message : t.invalid);
    } finally {
      setPending(false);
    }
  }

  return (
    <section aria-label={t.title} className="flex min-w-0 flex-col gap-3 break-words">
      <div className="flex flex-row flex-wrap items-center justify-between gap-2">
        <Text as="h2" className="text-xl font-bold">{t.title}</Text>
        <div className="flex flex-row flex-wrap items-center gap-2">
          {report && (
            <Button register="ui" variant="ghost" type="button" className="min-h-11" onClick={() => setReport(null)}>
              <span>{t.clear}</span>
            </Button>
          )}
          <Button register="ui" type="button" className="min-h-11" disabled={pending} onClick={() => file.current?.click()}>
            <span>{pending ? t.working : t.choose}</span>
          </Button>
          <Input type="file" ref={file} className="hidden" aria-label={t.choose} accept=".json,application/json"
            onChange={(e) => {
              const data = e.target.files?.[0];
              e.target.value = "";
              if (data) void load(data);
            }} />
        </div>
      </div>
      {!report && <Text tone="muted" role="status">{pending ? t.working : t.intro}</Text>}
      {error && <Text role="alert">{error}</Text>}
      {report && (
        <Panel material="plain" radius="lg" className="flex min-w-0 flex-col gap-3 p-4">
          <Text as="h3" className="font-bold">{report.goal}</Text>
          <Text role="status" className="font-semibold">{t.verdicts[report.verdict]}</Text>
          <Text tone="muted" type="caption">
            {[report.baseline.revision + " → " + report.current.revision, report.current.route, report.current.device,
              report.current.engine, report.current.fixture].join(" · ")}
          </Text>
          <div className="flex flex-row flex-wrap items-center justify-between gap-2">
            <div className="flex flex-col gap-1">
              <Text tone="muted" type="caption">{t.score}</Text>
              <Text className="text-xl font-bold tabular-nums">
                {report.before === null || report.after === null ? notMeasured : `${report.before} → ${report.after} / 100 (${(report.delta ?? 0) > 0 ? "+" : ""}${report.delta})`}
              </Text>
            </div>
            <Text>{t.coverage(report.coverage, report.groups.length)}</Text>
          </div>
          <Text tone="muted" type="caption">{t.basis}</Text>
          {report.groups.map((group) => (
            <div key={group.dimension} className="flex min-w-0 flex-col gap-1 border-t border-[color:var(--jd-line)] pt-3">
              <div className="flex flex-row flex-wrap items-center justify-between gap-2">
                <Text weight="bold">{group.dimension}</Text>
                <Text className="tabular-nums">
                  {group.before === null || group.after === null ? notMeasured : `${format(group.before)} → ${format(group.after)}`}
                </Text>
              </div>
              {group.metrics.map((m) => (
                <div key={m.name} className="flex min-w-0 flex-col gap-1">
                  <Text className={m.blocked ? "font-bold" : "text-sm"}>
                    {[m.blocked ? t.critical : "", m.name, m.direction, m.missed ? t.missed : ""].filter(Boolean).join(" · ")}
                  </Text>
                  <Text className="text-sm tabular-nums">
                    {`${m.previous ?? "—"} → ${m.current ?? "—"} ${m.unit} · ${m.better === "higher" ? "≥" : "≤"} ${m.target} ${m.unit}`}
                  </Text>
                  <details>
                    <summary className="min-h-11 cursor-pointer py-3 text-sm underline"><span>{t.evidence}</span></summary>
                    <Text type="caption" tone="muted" className="break-all">{m.evidence.map((e) => e || notMeasured).join(" → ")}</Text>
                  </details>
                </div>
              ))}
            </div>
          ))}
        </Panel>
      )}
    </section>
  );
}
