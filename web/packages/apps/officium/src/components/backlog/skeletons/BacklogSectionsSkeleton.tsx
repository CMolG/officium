import { Skeleton } from "@javadaba/ui";

/** The backlog while its sprints and cards load: two sections, each a heading bone and its card rows. */
export function BacklogSectionsSkeleton() {
  return (
    <div className="flex flex-col gap-6">
      {[0, 1].map((section) => (
        <div key={section} className="flex flex-col gap-2">
          <Skeleton className="h-4 w-32" />
          {[0, 1, 2].map((row) => (
            <Skeleton key={row} shape="block" className="h-14 w-full" />
          ))}
        </div>
      ))}
    </div>
  );
}
