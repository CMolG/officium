import { Skeleton } from "@javadaba/ui";

/** The search's results while the first run is in flight: the count line, then four rows of the result's height. */
export function SearchRowsSkeleton() {
  return (
    <div className="flex flex-col">
      <Skeleton className="mb-2 h-4 w-16" />
      <div className="flex flex-col gap-2">
        {[0, 1, 2, 3].map((row) => (
          <Skeleton key={row} shape="block" className="h-12 w-full" />
        ))}
      </div>
    </div>
  );
}
