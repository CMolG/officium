import { memoryGlossary } from "../configuration/memory-glossary";
import { scopedRepository } from "./backend-scope";
import type { WritingNote } from "./writing-notes";

const DEMO_TERMS = [{ canonical: "card", synonyms: ["ticket"] }];

/** The memory backend demonstrates the glossary warning with the same response shape as REST. */
export function memoryWritingNotes(projectId: string, fields: Record<string, string>): WritingNote[] {
  const glossary = memoryGlossary(projectId);
  const terms = scopedRepository() ? DEMO_TERMS : glossary.writingChecker ? glossary.terms : [];
  if (terms.length === 0) return [];

  const names = terms.flatMap(({ canonical, synonyms }) => synonyms.map((synonym) => {
    const escaped = synonym.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    return { canonical, synonym, wholeWord: new RegExp(`(?<![\\w-])${escaped}(?![\\w-])`, "i") };
  }));

  return Object.entries(fields).flatMap(([field, text]) =>
    text.split(/\r?\n/).flatMap((line, index) =>
      names.filter(({ wholeWord }) => wholeWord.test(line)).map(({ canonical, synonym }) => ({
        field,
        rule: "writing.W7",
        line: index + 1,
        message: `"${synonym}" is not the project's name for this. Write "${canonical}".`,
      })),
    ),
  );
}
