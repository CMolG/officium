import { Skeleton, Text } from "@javadaba/ui";

/** What the board already knows of a card: enough to name it while its body is read. */
export interface CardFace {
  key: string;
  title: string;
}

/** The card modal's header from the board face (key and title), then the body's bones while `getCard` is in flight. */
export function CardModalBodySkeleton({ face }: { face: CardFace }) {
  return (
    <>
      <Text type="ui" size="sm" tone="muted">
        {face.key}
      </Text>
      <Text type="ui" weight="semibold" size="lg">
        {face.title}
      </Text>
      <Skeleton className="h-4 w-full" />
      <Skeleton className="h-4 w-full" />
      <Skeleton className="h-4 w-2/3" />
    </>
  );
}
