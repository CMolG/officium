/** The sprint a card is in (JAVA-2185): its own, else its epic's. Planning an epic only reads through to its cards. */
export function effectiveSprintId(
  card: { sprintId: string | null; epic: string | null },
  byKey: ReadonlyMap<string, { sprintId: string | null }>,
): string | null {
  if (card.sprintId !== null) return card.sprintId;
  return card.epic === null ? null : (byKey.get(card.epic)?.sprintId ?? null);
}

/** The cards by key, which {@link effectiveSprintId} reads an epic's sprint from. */
export function cardsByKey<T extends { key: string }>(cards: readonly T[]): Map<string, T> {
  return new Map(cards.map((c) => [c.key, c]));
}
