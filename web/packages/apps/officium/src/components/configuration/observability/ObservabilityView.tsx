"use client";

import { useState } from "react";

import { Button, Input, Label, Note, Text, Textarea } from "@javadaba/ui";

import { useProjectOwner } from "../../../lib/configuration/use-project-owner";
import { useCopy } from "../../../lib/i18n/use-copy";
import { ConfigLoadError } from "../ConfigLoadError";
import { ConfigLoading } from "../ConfigLoading";
import { ConfigPage } from "../ConfigPage";
import { ConfigSection } from "../ConfigSection";
import { parseHeaders, useTelemetry } from "./use-telemetry";

/**
 * Configuration, Observability (JAVA-2160): where the project exports its agent runs as OpenTelemetry traces. Off until the
 * owner sets a collector's endpoint; then it shows whether the last delivery arrived. Header values are never shown.
 */
export function ObservabilityView({ projectId }: { projectId: string }) {
  const { isOwner } = useProjectOwner(projectId);
  const o = useTelemetry(projectId);
  const { configuration } = useCopy();
  const t = configuration.observability;
  const [endpoint, setEndpoint] = useState<string | null>(null);
  const [headers, setHeaders] = useState("");
  const s = o.settings;
  // Header values are write-only: once saved, the box empties and the page shows only the stored names.
  const [sawSaved, setSawSaved] = useState(false);
  if (o.saved !== sawSaved) {
    setSawSaved(o.saved);
    if (o.saved) setHeaders("");
  }
  const shown = endpoint ?? s?.endpoint ?? "";
  const failing = s?.enabled === true && s.lastStatus !== null && (s.lastStatus < 200 || s.lastStatus > 299);

  return (
    <ConfigPage title={configuration.sections.observability} lede={t.lede}>
      {o.loadError && !s && <ConfigLoadError title={t.loadFailed} detail={o.loadError} onRetry={o.retry} />}
      {!s && !o.loadError && <ConfigLoading label={t.loading} />}
      {s && (
        <ConfigSection title={t.title} hint={t.hint}>
          <Text className="text-sm font-medium" data-testid="telemetry-state">
            {!s.enabled ? t.off : failing ? t.failing : t.healthy}
          </Text>
          <div className="flex flex-col gap-1">
            <Label htmlFor="telemetry-endpoint" className="text-xs">{t.endpointLabel}</Label>
            <Input id="telemetry-endpoint" value={shown} disabled={!isOwner} placeholder="https://collector.example.com/v1/traces"
              onChange={(e) => setEndpoint(e.target.value)} />
          </div>
          {isOwner && (
            <div className="flex flex-col gap-1">
              <Label htmlFor="telemetry-headers" className="text-xs">{t.headersLabel}</Label>
              <Textarea id="telemetry-headers" rows={3} value={headers} placeholder="Authorization: Bearer ..."
                onChange={(e) => setHeaders(e.target.value)} />
              <Text className="text-xs text-[color:var(--jd-muted)]">
                {s.headerNames.length > 0 ? t.storedHeaders(s.headerNames) : t.noHeaders}
              </Text>
            </div>
          )}
          {s.enabled && s.lastAttemptAt && !failing && (
            <Text className="text-sm text-[color:var(--jd-muted)]">{t.lastDelivery(s.lastStatus ?? 0, s.lastAttemptAt)}</Text>
          )}
          {failing && (
            <Note tone="danger" data-testid="telemetry-failing">
              <strong>{t.failingLead(s.lastStatus ?? 0)}</strong> {s.lastError ?? ""} {t.failingBody}
            </Note>
          )}
          <Note tone="neutral"><strong>{t.sends.lead}</strong> {t.sends.body}</Note>
          {!isOwner && (
            <Note tone="neutral"><strong>{t.readOnly.lead}</strong> {t.readOnly.body}</Note>
          )}
          {o.saveError && <Note tone="danger"><strong>{t.saveFailed}</strong> {o.saveError}</Note>}
          {o.saved && <Note tone="success" role="status"><strong>{t.saved.lead}</strong> {t.saved.body}</Note>}
          {o.test && (
            <Note tone={o.test.status >= 200 && o.test.status < 300 ? "success" : "danger"} role="status">
              {o.test.status >= 200 && o.test.status < 300 ? t.testOk(o.test.status) : t.testFailed(o.test.status, o.test.error)}
            </Note>
          )}
          {isOwner && (
            <div className="flex flex-row flex-wrap gap-2">
              <Button type="button" register="ui" className="min-h-11" disabled={o.busy || shown.trim() === ""}
                onClick={() => void o.save(shown.trim(), headers.trim() === "" ? undefined : parseHeaders(headers))}>
                {o.busy ? t.saving : t.save}
              </Button>
              {s.enabled && (
                <>
                  <Button type="button" register="ui" variant="outline" className="min-h-11" disabled={o.busy} onClick={() => void o.runTest()}>
                    {t.test}
                  </Button>
                  <Button type="button" register="ui" variant="ghost" className="min-h-11" disabled={o.busy}
                    onClick={() => { setEndpoint(null); setHeaders(""); void o.turnOff(); }}>
                    {t.turnOff}
                  </Button>
                </>
              )}
            </div>
          )}
        </ConfigSection>
      )}
    </ConfigPage>
  );
}
