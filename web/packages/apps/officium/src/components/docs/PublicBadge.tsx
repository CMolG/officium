import { Badge, Text } from "@javadaba/ui";

/** Tells a member the page is shared to the web (JAVA-807). The word says it, not the colour. */
export function PublicBadge() {
  return (
    <span className="inline-flex shrink-0 flex-row" data-testid="doc-public-badge">
      <Badge register="tag" tone="info" fill="subtle" size="xs">
        <Text>Public</Text>
      </Badge>
    </span>
  );
}
