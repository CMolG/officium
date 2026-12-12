import { Skeleton } from "@javadaba/ui";

/** The time report's table while the timesheet loads: a header row and five entry rows. */
export function ReportSkeleton() {
  return (
    <div className="mt-6 flex flex-col gap-2">
      <Skeleton className="h-6 w-full" />
      {[0, 1, 2, 3, 4].map((row) => (
        <Skeleton key={row} className="h-8 w-full" />
      ))}
    </div>
  );
}
