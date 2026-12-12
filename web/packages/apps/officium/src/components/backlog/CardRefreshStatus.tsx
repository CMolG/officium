import { Button, Text } from "@javadaba/ui";

interface CardRefreshStatusProps {
  refreshing: boolean;
  notice?: string;
  onRetry?: () => void;
}

/** Tells readers when the visible copy is being checked or could not be refreshed. */
export function CardRefreshStatus({ refreshing, notice, onRetry }: CardRefreshStatusProps) {
  if (!refreshing && !notice) return null;
  return (
    <div
      role={notice ? "alert" : "status"}
      className="flex shrink-0 flex-row flex-wrap items-center gap-2 border-b border-[color:var(--jd-line)] px-4 py-2 text-sm text-[color:var(--jd-muted)]"
    >
      <Text className="min-w-0">
        {notice ? `Couldn't refresh this card. The displayed details may be out of date. ${notice}` : "Checking for updates to this card…"}
      </Text>
      {notice && onRetry && (
        <Button type="button" register="ui" variant="outline" className="min-h-11 min-w-11" onClick={onRetry}>
          <Text>Retry</Text>
        </Button>
      )}
    </div>
  );
}
