// The worked examples of the study sheets (JAVA-1628): one real card of Officium's own board per category and one per
// UX/UI spike. Keys, titles and facts only, never prose: the two sentences each sheet shows are in the copy modules
// (`lib/i18n/en-study.ts`, `es-study.ts`). A specimen's path is computed from the default table, so it cannot drift.
import type { Category, Signal, SpikeSubtype } from "../backlog/types";

export interface Specimen {
  /** The card's key on Officium's board. Shown as text: the board is private, so a viewer cannot open it. */
  key: string;
  /** The card's title as it was written on the board. */
  title: string;
  category: Category;
  subtype: SpikeSubtype | null;
  signals: readonly Signal[];
}

export const SPECIMENS: readonly Specimen[] = [
  { key: "JAVA-1523", title: "Officium: AI work profiles, a quality ledger on every review, and a remote Start/Stop for the autoloop", category: "epic", subtype: null, signals: ["touches-ui", "touches-hot-paths-or-heavy-queries", "touches-data-schema", "touches-infrastructure"] },
  { key: "JAVA-1566", title: "Officium backlog: a search box finds cards across every sprint block", category: "feature", subtype: null, signals: ["touches-ui"] },
  { key: "JAVA-955", title: "Curriculum onboarding: free CV review, an optional career plan first, then upload and a diagnosis aligned with the plan", category: "userStory", subtype: null, signals: ["touches-auth-permissions-or-personal-data", "touches-ui", "touches-data-schema"] },
  { key: "JAVA-1552", title: "Officium docs: a Draft badge marks unpublished pages, and the misleading Live label goes", category: "enhancement", subtype: null, signals: ["touches-ui"] },
  { key: "JAVA-1547", title: "Officium board: the agent-work tray covers the columns on a laptop-height screen, so the board cannot be scrolled", category: "bug", subtype: null, signals: ["touches-ui"] },
  { key: "JAVA-1570", title: "Officium: the summons modal trapped the person in production (no scroll, no way out) and opened with no agent asking", category: "hotfix", subtype: null, signals: ["touches-ui"] },
  { key: "JAVA-1571", title: "@javadaba/ui Dialog: `*:shrink-0` broke every dialog that clips its box and scrolls a child (summons, card modal, form modal)", category: "regression", subtype: null, signals: ["touches-ui"] },
  { key: "JAVA-1387", title: "Officium app: split TaskModal (922) and Board (731) into hooks and one-component parts, 3 of 8", category: "refactor", subtype: null, signals: ["touches-ui"] },
  { key: "JAVA-1375", title: "Officium board: the full card load runs two queries per card and ships every action plan", category: "technicalDebt", subtype: null, signals: ["touches-hot-paths-or-heavy-queries"] },
  { key: "JAVA-899", title: "Deploy: the STARTED Telegram notice goes out as soon as the affected services are known, never held by the finish-time estimate", category: "infrastructure", subtype: null, signals: ["touches-infrastructure"] },
  { key: "JAVA-1478", title: "Officium Docs: a person who loses access to a project loses their stars and Recent there", category: "security", subtype: null, signals: ["touches-auth-permissions-or-personal-data"] },
  { key: "JAVA-1631", title: "Officium load baseline: a re-runnable rig on a project of Javadaba's size, and where an authenticated load spends its time", category: "spike", subtype: "technical", signals: ["touches-hot-paths-or-heavy-queries"] },
  { key: "JAVA-516", title: "Design the role and category sheets: brutalist + hand-drawn, better than the app sheets", category: "spike", subtype: "ux-ui", signals: ["touches-ui"] },
  { key: "JAVA-804", title: "Epic test gate: Officium Docs on Outline's model (JAVA-788): full local suite green, fix what the epic broke", category: "testing", subtype: null, signals: [] },
  { key: "JAVA-1134", title: "Migrate the quick-action walls to card requests once JAVA-1122 runs in production", category: "routine", subtype: null, signals: [] },
  { key: "JAVA-784", title: "Write the first built-in Officium pages to the schema: the concepts a user needs", category: "documentation", subtype: null, signals: [] },
];
