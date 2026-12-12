"use client";

import { useEffect, useMemo, useState } from "react";
import { Button, Input, Note, Radio, Text } from "@javadaba/ui";

import { getBacklogRepository } from "../../lib/backlog/get-repository";
import type { GithubIssueIntake } from "../../lib/backlog/github-issue-repository";

const messageOf = (err: unknown) => (err instanceof Error ? err.message : "Couldn't reach the Officium API.");

/**
 * One connected repository's issues lane (card://JAVA-2158), off until the owner turns it on: with it on,
 * an issue carrying the label becomes a card. The owner saves; the label field is blank for the default.
 */
export function GithubIssueLane({ projectId, repo }: { projectId: string; repo: string }) {
  const repository = useMemo(() => getBacklogRepository(), []);
  const [saved, setSaved] = useState<GithubIssueIntake | null>(null);
  const [enabled, setEnabled] = useState(false);
  const [label, setLabel] = useState("");
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<{ tone: "success" | "danger"; text: string } | null>(null);

  const adopt = (value: GithubIssueIntake) => {
    setSaved(value);
    setEnabled(value.enabled);
    setLabel(value.label);
  };

  useEffect(() => {
    let cancelled = false;
    repository.getGithubIssueIntake(projectId, repo).then(
      (value) => !cancelled && adopt(value),
      (err: unknown) => !cancelled && setNote({ tone: "danger", text: messageOf(err) }),
    );
    return () => {
      cancelled = true;
    };
  }, [repository, projectId, repo]);

  async function save() {
    setBusy(true);
    setNote(null);
    try {
      const value = await repository.setGithubIssueIntake(projectId, repo, enabled, label);
      adopt(value);
      setNote({ tone: "success", text: value.enabled ? `Issues labeled "${value.label}" become cards.` : "Issues are not read." });
    } catch (err) {
      setNote({ tone: "danger", text: messageOf(err) });
    } finally {
      setBusy(false);
    }
  }

  if (!saved) return note ? <Note tone="danger">{note.text}</Note> : null;
  const dirty = enabled !== saved.enabled || (label.trim() || "officium") !== saved.label;
  return (
    <fieldset aria-label={`Issues lane of ${repo}`} className="flex flex-col gap-3 rounded-[var(--radius-jd-lg)] bg-[color:var(--jd-card)] px-4 py-3" disabled={busy}>
      <Text className="break-words font-mono text-sm">{repo}</Text>
      <Radio name={`issues-${repo}`} checked={!enabled} onChange={() => setEnabled(false)} description="Issues are not read.">
        Off
      </Radio>
      <Radio
        name={`issues-${repo}`}
        checked={enabled}
        disabled={saved.issuesPermission === "missing"}
        onChange={() => setEnabled(true)}
        description="An issue with the label below becomes a card."
      >
        On
      </Radio>
      {saved.issuesPermission === "missing" && (
        <Note tone="danger" role="status">
          <Text>
            The GitHub App cannot write to issues on this repository yet. Ask its owner to approve the Issues permission.{" "}
            {saved.approvalUrl && (
              <a className="underline" href={saved.approvalUrl} target="_blank" rel="noreferrer">
                <Text>Approve on GitHub</Text>
              </a>
            )}
          </Text>
        </Note>
      )}
      {enabled && <Input aria-label={`Label for ${repo}`} value={label} placeholder="officium" onChange={(e) => setLabel(e.target.value)} />}
      <div className="flex flex-row flex-wrap items-center gap-2">
        <Button type="button" register="ui" className="min-h-11" disabled={!dirty} onClick={() => void save()}>
          <Text>Save</Text>
        </Button>
        {note && (
          <Note tone={note.tone} role={note.tone === "danger" ? "alert" : "status"}>
            {note.text}
          </Note>
        )}
      </div>
    </fieldset>
  );
}
