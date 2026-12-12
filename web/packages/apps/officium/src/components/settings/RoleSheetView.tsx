"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { useAuthSession } from "@javadaba/account";
import { Link } from "@javadaba/ui/navigation";
import { Button, Select, Skeleton, Text, typeClass } from "@javadaba/ui";

import { getBacklogRepository } from "../../lib/backlog/get-repository";
import { readRecents } from "../../lib/backlog/last-project";
import type { BoardCard } from "../../lib/backlog/board-copy";
import { useOpenCards } from "../backlog/board/use-open-cards";
import { ApiError } from "../../lib/backlog/api-error";
import { useProjectList } from "../../lib/backlog/project-list";
import { DEFAULT_ROLE_MATRIX, PHASE_VERB, roleLabel } from "../../lib/backlog/role-config";
import { specimenForRole } from "../../lib/backlog/role-eligibility";
import { mainPhase, roleCells, roleSignalCells, roleSuggestions, unnamedPhases } from "../../lib/backlog/role-matrix";
import { parseRoleSheet } from "../../lib/backlog/role-sheet";
import type { Project, RoleSheet } from "../../lib/backlog/types";
import { SPECIMENS } from "../../lib/study/specimens";
import { RoleEligibleCards } from "./RoleEligibleCards";
import { RoleDoesSection } from "./RoleDoesSection";
import { RoleFingerprint } from "./RoleFingerprint";
import { RoleModsSection } from "./RoleModsSection";
import { RolePhaseTrack } from "./RolePhaseTrack";
import { StudyExample } from "./StudyExample";
import { Crumbs, KICKER, SectionHead, SheetLoading } from "./SheetParts";
import { useCopy } from "../../lib/i18n/use-copy";

type Load<T> = { state: "loading" } | { state: "ready"; value: T } | { state: "error"; message: string };

/** `roles.get` as the page reads it: the sheet, `unknown` for an id the catalog lacks (404 unknown_role), or a failed read. */
type SheetRead = { state: "loading" } | { state: "ready"; sheet: RoleSheet } | { state: "unknown" } | { state: "error"; message: string };

function errorText(err: unknown): string {
  if (err instanceof ApiError && err.status === 404) return "This project doesn't exist, or you're not one of its members.";
  return err instanceof Error ? err.message : "Couldn't reach the Officium API.";
}

/**
 * A role's sheet (JAVA-517, to JAVA-516's design, rewritten as study material by JAVA-1628): what the role does,
 * from its atom in Fluxor's catalog, where it works on Officium's default table, and a worked example from a real
 * card. The cards it can take now are the one live part: they read the project the person picks.
 */
export function RoleSheetView({ roleId }: { roleId: string }) {
  const repository = useMemo(() => getBacklogRepository(), []);
  const projects = useProjectList();
  const { session } = useAuthSession();
  const accountId = session?.accountId;
  const { study, configuration } = useCopy();
  const open = useMemo(() => projects?.filter((p) => p.archivedAt === null) ?? null, [projects]);
  const [chosen, setChosen] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  // A retry unmounts its button into a skeleton: focus goes to the section's heading first (WCAG 2.4.3).
  const doesHeading = useRef<HTMLHeadingElement>(null);
  const cardsHeading = useRef<HTMLHeadingElement>(null);
  const retry = (heading: React.RefObject<HTMLHeadingElement | null>) => {
    heading.current?.focus();
    setAttempt((n) => n + 1);
  };
  // card://JAVA-1569: the role's sheet itself, from Fluxor's catalog through the API (`roles.get`).
  const [sheetRead, setSheetRead] = useState<{ key: string; read: SheetRead } | null>(null);

  // The project whose live cards the section reads: the one picked here, else the last one opened.
  const project: Project | null = useMemo(() => {
    if (!open || open.length === 0) return null;
    const recent = readRecents(accountId).find((id) => open.some((p) => p.id === id));
    return open.find((p) => p.id === (chosen ?? recent)) ?? open[0];
  }, [open, chosen, accountId]);
  const projectId = project?.id ?? null;
  const openCards = useOpenCards({ projectId, repository });

  const readKey = `${roleId}:${attempt}`;
  useEffect(() => {
    if (!projectId) return;
    let cancelled = false;
    const key = `${roleId}:${attempt}`;
    repository.getRole(projectId, roleId).then(
      (sheet) => !cancelled && setSheetRead({ key, read: { state: "ready", sheet } }),
      (err: unknown) =>
        !cancelled &&
        setSheetRead({
          key,
          read:
            err instanceof ApiError && err.code === "unknown_role"
              ? { state: "unknown" }
              : { state: "error", message: errorText(err) },
        }),
    );
    return () => {
      cancelled = true;
    };
  }, [projectId, roleId, repository, attempt]);
  // The role's eligible open cards, from the board's copy (JAVA-1633): `eligibleRoles` is on each card's face.
  const cards: Load<BoardCard[]> = openCards.cards
    ? { state: "ready", value: openCards.cards.filter((card) => card.eligibleRoles.includes(roleId)) }
    : openCards.error
      ? { state: "error", message: openCards.error }
      : { state: "loading" };

  // With no project there is no one to ask for the sheet (`roles.get` is per project): say so instead of loading forever.
  const noProject = open !== null && open.length === 0;
  const sheetState: SheetRead = sheetRead?.key === readKey ? sheetRead.read : { state: "loading" };
  const sheet = sheetState.state === "ready" ? sheetState.sheet : null;
  const atom = sheet ? parseRoleSheet(sheet.body) : null;
  const label = roleLabel(roleId);
  const named = roleCells(DEFAULT_ROLE_MATRIX, roleId).length + roleSignalCells(DEFAULT_ROLE_MATRIX, roleId).length > 0;
  const tabled = roleSuggestions(DEFAULT_ROLE_MATRIX).includes(roleId);

  // The catalog says no such role: a role the default table names is one whose sheet isn't written yet, and anything
  // else is not a role. A failed read can't tell the two apart, so it is not "not found".
  if (sheetState.state === "unknown" && !tabled && !named) {
    if (open === null) {
      return (
        <Page label={label}>
          <SheetLoading label={`Loading ${roleId}`} />
        </Page>
      );
    }
    return (
      <Page label={roleId}>
        <div role="alert" className="flex flex-col items-start gap-3 rounded-[var(--radius-jd-lg)] border border-[color:var(--jd-line)] p-6">
          <Text className={KICKER}>Not found</Text>
          <Text className="font-semibold">{`There's no role called "${roleId}".`}</Text>
          <Text className="text-sm text-[color:var(--jd-muted)]">Role names come from Fluxor&apos;s catalog. It may have been renamed.</Text>
          <Button asChild register="ui" variant="outline" className="min-h-11 min-w-0 max-w-full whitespace-normal text-center">
            <Link href="/app/configuration/roles">
              <Text>See all roles</Text>
            </Link>
          </Button>
        </div>
      </Page>
    );
  }

  const main = mainPhase(DEFAULT_ROLE_MATRIX, roleId);
  const drift = atom ? unnamedPhases(DEFAULT_ROLE_MATRIX, roleId, atom.phases) : [];
  const description = sheet ? (atom?.mission ?? sheet.description) : null;
  const specimen = specimenForRole(SPECIMENS, roleId, DEFAULT_ROLE_MATRIX);

  return (
    <Page label={label}>
      <header className="flex flex-col gap-10 @4xl:flex-row @4xl:items-stretch">
        <div className="flex min-w-0 flex-1 flex-col gap-4">
          <Text className={KICKER}>{`Role · ${main ? PHASE_VERB[main] : "Unassigned"} · From Fluxor's catalog`}</Text>
          <h1 className={`break-words ${typeClass("display-m")}`}>
            {label}
            <span aria-hidden="true" className="text-[color:var(--jd-accent-ink)]">
              .
            </span>
          </h1>
          {noProject ? (
            <>
              <Text as="p" className="max-w-[62ch] text-base text-[color:var(--jd-muted)]">
                {study.roleNeedsProject}
              </Text>
              <Button asChild register="ui" variant="outline" className="min-h-11 self-start">
                <Link href="/app">
                  <Text>{configuration.goToProjects}</Text>
                </Link>
              </Button>
            </>
          ) : sheetState.state === "loading" ? (
            <Skeleton className="h-10 w-2/3" />
          ) : sheetState.state === "unknown" ? (
            <>
              <Text as="p" className="max-w-[34ch] break-words font-[family-name:var(--font-jd-serif)] text-2xl italic leading-tight sm:text-3xl">
                Its description isn&apos;t written yet.
              </Text>
              <Text as="p" className="max-w-[62ch] text-base text-[color:var(--jd-muted)]">
                Until it is, this role works a card under the Phase Contract that card states.
              </Text>
            </>
          ) : sheet ? (
            <>
              <Text as="p" className="max-w-[34ch] break-words font-[family-name:var(--font-jd-serif)] text-2xl italic leading-tight sm:text-3xl">
                {atom?.title ?? sheet.title}
              </Text>
              <Text as="p" className="max-w-[62ch] text-base text-[color:var(--jd-muted)]">
                {description}
              </Text>
            </>
          ) : null}
        </div>
        <div className="flex w-full min-w-0 flex-col justify-end @4xl:max-w-md">
          <RoleFingerprint matrix={DEFAULT_ROLE_MATRIX} defaults={DEFAULT_ROLE_MATRIX} role={roleId} />
        </div>
      </header>

      <RoleDoesSection
        state={noProject ? "ready" : sheetState.state === "loading" ? "loading" : sheetState.state === "error" ? "error" : "ready"}
        atom={atom}
        drift={drift}
        message={sheetState.state === "error" ? sheetState.message : undefined}
        onRetry={() => retry(doesHeading)}
        headingRef={doesHeading}
      />

      {specimen && <StudyExample id="role-example" specimen={specimen} marked={roleId} />}

      <RoleModsSection roleId={roleId} projectId={projectId} body={sheet?.body ?? null} />

      <section aria-labelledby="role-works" className="flex flex-col gap-5">
        <SectionHead id="role-works">Where it works</SectionHead>
        <RolePhaseTrack matrix={DEFAULT_ROLE_MATRIX} role={roleId} project={null} />
      </section>

      {project && (
        <section aria-labelledby="role-cards" className="flex flex-col gap-5">
          <div className="flex flex-row flex-wrap items-end justify-between gap-4">
            <SectionHead id="role-cards" headingRef={cardsHeading}>Cards it can take now</SectionHead>
            {open && open.length > 1 && (
              <Select
                aria-label="Project"
                value={project.id}
                onChange={setChosen}
                options={open.map((p) => ({ value: p.id, label: p.name }))}
                className="min-h-11 w-full sm:w-64"
              />
            )}
          </div>
          <RoleEligibleCards
            cards={cards}
            project={project}
            onRetry={() => {
              retry(cardsHeading);
              void openCards.catchUp();
            }}
          />
        </section>
      )}

      <footer className="flex flex-col items-start gap-4 border-t border-[color:var(--jd-line)] pt-5 sm:flex-row sm:items-center sm:justify-between">
        <Text as="p" className="max-w-[56ch] text-sm text-[color:var(--jd-muted)]">
          {`What this role does is written in Fluxor's catalog and is read-only here. ${study.configure.generic}.`}
        </Text>
        {project?.role === "owner" && (
          <Button asChild register="ui" variant="outline" className="min-h-11 min-w-0 max-w-full whitespace-normal text-center">
            <Link href={`/app/configuration/p/${project.id}/work-profile`}>
              <Text>
                {`Change it for ${project.name} `}
                <Text aria-hidden="true">→</Text>
              </Text>
            </Link>
          </Button>
        )}
      </footer>
    </Page>
  );
}

function Page({ label, children }: { label: string; children: React.ReactNode }) {
  const configuration = useCopy().configuration;
  return (
    // Inside <main>, the sheet's <header> and <footer> are its own, not a second page banner and contentinfo.
    <main className="officium-rise @container mx-auto flex w-full max-w-5xl flex-col gap-12 px-4 py-6 sm:gap-14 sm:px-6">
      <Crumbs trail={[{ label: configuration.title }, { label: "Roles", href: "/app/configuration/roles" }]} here={label} />
      {children}
    </main>
  );
}
