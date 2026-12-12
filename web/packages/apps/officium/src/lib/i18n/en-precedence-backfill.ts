const cards = (n: number) => `${n} ${n === 1 ? "card" : "cards"}`;

/** Configuration · Precedence · bringing a rule's open cards into the sprint (JAVA-1819): the control, the dialog and its states. */
export const enPrecedenceBackfill = {
  control: "Bring open cards into the sprint",
  unsavedReason: "Save the rules first: this acts on the saved rule, not on your changes.",
  title: (rule: string) => `Bring open cards into the sprint: ${rule}`,
  description: "Moves the open cards this rule ranks into the active sprint. It does not change any priority, and it cannot be undone.",
  loading: "Looking for open cards…",
  loadFailed: "Couldn't load the cards.",
  loadFailedHelp: "The rules are unchanged. Try again.",
  retry: "Try again",
  summary: (count: number, sprint: string) => `${cards(count)} of this rule ${count === 1 ? "sits" : "sit"} outside ${sprint}.`,
  cardsLabel: "Cards to bring in",
  where: (sprint: string | null) => (sprint === null ? "Backlog" : sprint),
  zero: (sprint: string) => `Nothing to bring in: every open card of this rule is already in ${sprint}.`,
  confirm: (count: number, sprint: string) => `Bring ${cards(count)} into ${sprint}`,
  working: "Moving…",
  close: "Close",
  cancel: "Cancel",
  moved: (count: number, sprint: string) => `Moved ${cards(count)} into ${sprint}.`,
  conflict: { lead: "Changed elsewhere.", body: "Another owner saved the rules first. The list below is reloaded; nothing was moved." },
  noSprint: { lead: "No active sprint.", body: "Start a sprint, then come back: there is nowhere to bring the cards." },
  applyFailed: "Couldn't move the cards.",
};
