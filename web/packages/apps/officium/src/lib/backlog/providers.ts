import type { Effort, ProviderEntry, RunConfig } from "./role-matrix-types";

/** What the board serves for Claude Code (card://JAVA-2227); the fallback before `meta.providers` arrives. */
export const CLAUDE_CODE_ENTRY: ProviderEntry = {
  id: "claude-code",
  label: "Claude Code",
  efforts: ["low", "medium", "high", "xhigh", "max"],
};

/** The provider a run config runs on: no provider reads as Claude Code. */
export function providerOf(run: Pick<RunConfig, "provider">): string {
  return run.provider ?? "claude-code";
}

/** The efforts a provider takes (none for a provider with no effort control); an unknown provider takes none. */
export function effortsOf(providers: readonly ProviderEntry[], provider: string): readonly Effort[] {
  return providers.find((p) => p.id === provider)?.efforts ?? [];
}

/** `run` moved to `provider`: its effort is kept when the provider takes it, else the provider's middle one (null when it has none). */
export function withProvider(providers: readonly ProviderEntry[], run: RunConfig, provider: string): RunConfig {
  const efforts = effortsOf(providers, provider);
  const effort = run.effort && efforts.includes(run.effort) ? run.effort : (efforts[Math.floor((efforts.length - 1) / 2)] ?? null);
  return { ...run, provider, effort };
}

/** The three providers the board seeds (card://JAVA-2227), as `meta.providers` serves them. */
export const SEEDED_PROVIDERS: readonly ProviderEntry[] = [
  CLAUDE_CODE_ENTRY,
  { id: "codex", label: "Codex", efforts: ["low", "medium", "high"] },
  { id: "local", label: "Local model", efforts: [] },
];

/** Why `run` cannot run on its provider, in the board's words, or null when it can (`RunMatrix.validate` on the server). */
export function providerRunError(providers: readonly ProviderEntry[], run: Pick<RunConfig, "provider" | "effort">): string | null {
  const provider = providerOf(run);
  const entry = providers.find((p) => p.id === provider);
  if (!entry) return `Unknown provider "${provider}"; the known providers are ${providers.map((p) => p.id).join(", ")}.`;
  if (entry.efforts.length === 0) return run.effort === null ? null : `${entry.label} has no effort control; send effort null.`;
  return run.effort !== null && entry.efforts.includes(run.effort) ? null : `${entry.label} takes the efforts ${entry.efforts.join(", ")}.`;
}
