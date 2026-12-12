import type { CapabilityError } from "./project-capabilities";

export const OLLAMA_MANIFEST: Record<string, unknown> = {
  id: "local-vision",
  kind: "capability",
  version: "1.0.0",
  summary: "Review images locally",
  providers: ["local"],
  models: ["local/vision"],
  surfaces: [{ name: "ollama" }],
  roles: ["backend-developer"],
  toolTier: "write",
  useWhen: "Inspect a supplied image",
  avoidWhen: "No image is supplied",
  approaches: [
    {
      id: "local",
      invoke: "ollama run vision\ninspect the supplied file",
      inputs: ["image"],
      evidence: ["report"],
    },
  ],
  readiness: { check: "ollama list", expect: "vision" },
  costClass: "free",
};

// Keep each raw value until submission so malformed JSON and optional values survive correction.
export const MANIFEST_FIELDS = [
  ["id", "ID", false],
  ["summary", "Summary", false],
  ["version", "Semantic version", false],
  ["providers", "Providers", true],
  ["models", "Models", true],
  ["surfaces", "Surfaces", true],
  ["roles", "Roles", true],
  ["toolTier", "Tool tier", false],
  ["useWhen", "Use when", false],
  ["avoidWhen", "Avoid when", false],
  ["approaches", "Approaches", true],
  ["readiness", "Readiness", true],
  ["costClass", "Cost class", false],
] as const;
export const OPTIONAL_FIELDS = [
  ["$schema", "Schema URL", false],
  ["kind", "Kind", false],
  ["stability", "Stability", false],
  ["aliases", "Aliases", true],
  ["os", "Operating systems", true],
  ["unavailableOn", "Unavailable on", true],
  ["setup", "Setup", true],
  ["satisfies", "Satisfies", true],
  ["tools", "Tools", true],
] as const;
export const ALL_FIELDS = [...MANIFEST_FIELDS, ...OPTIONAL_FIELDS];
export const fieldFor = (path: string) =>
  ALL_FIELDS.find(
    ([key]) => path === `/${key}` || path.startsWith(`/${key}/`),
  )?.[0];
export const draftFrom = (manifest: Record<string, unknown>) =>
  Object.fromEntries(
    ALL_FIELDS.map(([key, , json]) => [
      key,
      manifest[key] === undefined
        ? ""
        : json
          ? JSON.stringify(manifest[key], null, 2)
          : String(manifest[key]),
    ]),
  );
export function parseDraft(
  draft: Record<string, string>,
  original: Record<string, unknown>,
) {
  const manifest = { ...original };
  const errors: CapabilityError[] = [];
  for (const [key, , json] of ALL_FIELDS) {
    if (
      (!draft[key] && OPTIONAL_FIELDS.some(([optional]) => optional === key)) ||
      (key === "models" && !draft[key])
    ) {
      delete manifest[key];
    } else if (json) {
      try {
        manifest[key] = JSON.parse(draft[key]);
      } catch {
        errors.push({
          path: `/${key}`,
          message: "Enter valid JSON for this field.",
        });
      }
    } else manifest[key] = draft[key];
  }
  return { manifest, errors };
}
