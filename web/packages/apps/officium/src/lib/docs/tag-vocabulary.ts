/** The bounds the API puts on a project's tag vocabulary (JAVA-2244); the memory backend and the settings view share them. */
export const MAX_VOCABULARY_TAGS = 200;
export const MAX_TAG_LENGTH = 40;
const KEBAB = /^[a-z0-9]+(-[a-z0-9]+)*$/;

/** A comma or line separated list into tags: trimmed, empty entries dropped. */
export const parseTags = (text: string): string[] =>
  text
    .split(/[,\n]/)
    .map((tag) => tag.trim())
    .filter((tag) => tag !== "");

/** Why a vocabulary is refused, or null when it is valid: kebab-case, 1 to 40 characters, no duplicates, at most 200. */
export function vocabularyProblem(tags: string[]): string | null {
  if (tags.length > MAX_VOCABULARY_TAGS) return `Declare at most ${MAX_VOCABULARY_TAGS} tags.`;
  const bad = tags.find((tag) => tag.length > MAX_TAG_LENGTH || !KEBAB.test(tag));
  if (bad !== undefined) return `"${bad}" is not a tag: use lower-case words joined by hyphens, up to ${MAX_TAG_LENGTH} characters.`;
  const duplicate = tags.find((tag, index) => tags.indexOf(tag) !== index);
  return duplicate === undefined ? null : `"${duplicate}" is declared twice.`;
}
