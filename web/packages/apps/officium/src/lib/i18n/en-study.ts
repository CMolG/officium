/**
 * The study sheets' own words in English (JAVA-1628): the worked examples, the path a card takes and the
 * steps of the Roles and Categories guides. Catalog text (role atoms, the category guide, mod bodies, card
 * titles) stays English as served; this file is what the page itself says.
 */
export const studyEn = {
  /** Two sentences per specimen, written from its card's description and closing comments (`lib/study/specimens.ts`). */
  specimens: {
    "JAVA-1523": {
      asked: "Let the owner choose how agents work a project, from named work profiles, and measure what each choice costs. Plus a remote start and stop for the autoloop.",
      went: "Five of its six cards are done. The epic waits on the sixth, which is still open.",
    },
    "JAVA-1566": {
      asked: "A search box on the backlog that finds cards in every sprint block by key, title, excerpt, epic and tag, with the query kept in the address.",
      went: "Shipped in one card. A reviewer checked it at a laptop and a phone width and approved it with minor observations.",
    },
    "JAVA-955": {
      asked: "Someone who clicks the free CV review gets a real diagnosis, after an optional career plan that focuses it.",
      went: "Four review rounds before it shipped. The last reviewer passed it, and it went out as one pull request.",
    },
    "JAVA-1552": {
      asked: "Stop the word Live on live pages, and mark an unpublished page with a Draft badge instead.",
      went: "The Draft badge sits beside an unpublished page's title and in the tree; a published page shows nothing. A UX reviewer passed it on screens at two widths.",
    },
    "JAVA-1547": {
      asked: "On a laptop-height screen the agent-work tray covered the board's columns, so the board could not be scrolled.",
      went: "A red end-to-end test showed the fault first. The tray now starts collapsed and never covers more than a third of the board. Approved in review.",
    },
    "JAVA-1570": {
      asked: "The summons modal opened with no agent asking, and in production it had no scroll and no way out.",
      went: "Fixed the same day and deployed. The summons now shows only while an agent asks, and a click outside it counts as Later.",
    },
    "JAVA-1571": {
      asked: "A rule in the shared dialog stopped every clipped dialog from scrolling its own content.",
      went: "Fixed in the shared dialog and pinned by an end-to-end test with 21 items, which fails under the old rule.",
    },
    "JAVA-1387": {
      asked: "Split the two largest files of the board into hooks and small parts, without changing what a person sees.",
      went: "Done in three commits: a characterization test first, then the split. A comparison of the page's markup in eight states matched before and after.",
    },
    "JAVA-1375": {
      asked: "Loading the board ran two database queries for every card and sent every card's full plan.",
      went: "Links and blockers are read once per list, and the board no longer receives the two long texts. A reviewer with a performance lens passed it.",
    },
    "JAVA-899": {
      asked: "The STARTED notice to Telegram waited for a finish-time estimate that could take almost five minutes.",
      went: "The estimate now has a 20-second limit. The next production deploy sent the notice 27 seconds after the services were known, down from 4 min 51 s.",
    },
    "JAVA-1478": {
      asked: "A person who lost access to a project kept their stars and recent pages there.",
      went: "All four writes that end access now erase that person's rows in the project, and a second way in keeps them. A security review approved it.",
    },
    "JAVA-1631": {
      asked: "Where an authenticated Officium load spends its time, measured before any change, on a project of realistic size.",
      went: "A re-runnable rig and a ranked table. The largest cost was paging the whole project; next came a WebGL context per card on the warm board.",
    },
    "JAVA-516": {
      asked: "What a role sheet and a category sheet should look like, better than the app's own sheets, with an admission test.",
      went: "The mockup passed two reviews on contrast, touch targets and the keyboard. The spike then closed with its recommendation for the builders.",
    },
    "JAVA-804": {
      asked: "Run the full suite once after the epic's cards, and fix what the epic broke.",
      went: "The gate ran on the merged tree: 39 of 41 suites green, and the other two classified to their own cards.",
    },
    "JAVA-1134": {
      asked: "Move the quick-action walls to card requests once the feature runs in production.",
      went: "Three walls were closed, each after its action was already done. The others stayed open, with the reason on each card.",
    },
    "JAVA-784": {
      asked: "The first built-in pages a user meets, written to the page schema and checked against the product.",
      went: "Twelve pages, each claim checked against the code. Two review rounds found wrong claims; a third review passed them.",
    },
  },
  example: {
    heading: "A worked example",
    source: "A real card from Officium's own board",
    asked: "It asked for",
    went: "How it went",
    path: "The path the board gives it",
    marked: "This role",
    markedMod: "This mod",
    mounted: (roles: string) => `If a work profile mounts this mod on Bug, in To do & In progress, every card like JAVA-1547 reads it under ${roles}.`,
    required: (roles: string, phase: string) => `In ${phase}, ${roles} always follow this mod, on every card that reaches them.`,
    noRoles: "No phase of this card gives it a role.",
  },
  phase: {
    refine: "Refine",
    action: "To do & In progress",
    ready: "Ready",
    review: "Review",
    deploy: "Deploy",
  },
  modNeedsProject: "A mod's description is read through one of your projects. Create a project to see what this mod asks.",
  roleNeedsProject: "A role's description is read through one of your projects. Create a project to see what this role does.",
  configure: {
    link: (project: string) => `Configure ${project} in Work Profile`,
    generic: "Configure this in Work Profile",
    none: "A project can change any cell. Create or open one to configure it.",
  },
  categoryOrder: {
    heading: "How a card gets its category",
    lede: "Every category whose description fits is a candidate. The first one in this order, after the Excludes lines have moved look-alikes out, is the category the board gives the card.",
    steps: [
      "Every category whose description fits the card is a candidate.",
      "An Excludes line moves a look-alike to the category where it belongs.",
      "If several candidates remain, the first in this order wins.",
    ],
    epicNote: "An epic is never chosen by this order: it groups other cards.",
    number: (n: number, total: number) => `Number ${n} of ${total} in the tie-break`,
    epicNumber: "Never chosen by the tie-break",
  },
  roles: {
    heading: "How a card reaches a role",
    lede: "Every card moves through five phases. In each, the board hands it to a few roles and says which model works it and how hard it thinks.",
    steps: [
      "Its status says the phase.",
      "Its category and signals pick a row of the table.",
      "That row's cell for the phase lists the roles, the model and effort, and the mods.",
      "An agent takes the card under one role and follows that role's sheet.",
    ],
    legend: {
      refine: "Refine plans, with no code changes.",
      action: "To do and In progress build.",
      ready: "Ready hands over and checks against what the card asked.",
      review: "Review verifies, by someone who did not build it.",
      deploy: "Deploy ships, and is checked in production.",
    },
    defaultTable: "Officium ships this table. A project can change any cell in its Work Profile.",
    worksOf: (cells: number, total: number, phases: number) =>
      `It works ${cells} of ${total} cells, in ${phases} ${phases === 1 ? "phase" : "phases"}.`,
  },
};

export type StudyCopy = typeof studyEn;
