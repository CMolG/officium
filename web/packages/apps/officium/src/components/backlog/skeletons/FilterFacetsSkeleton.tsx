import { LoadingRegion, Skeleton } from "@javadaba/ui";

/** The epic, tag and assignee pickers while the project's facets are unknown: three bones of a picker's height. */
export function FilterFacetsSkeleton({ pickerClassName }: { pickerClassName: string }) {
  return (
    <LoadingRegion
      loading
      label="Loading the filters"
      className="contents"
      fallbackClassName="contents"
      fallback={[0, 1, 2].map((slot) => (
        <Skeleton key={slot} shape="block" className={`h-11 rounded-[var(--radius-jd-sm)] ${pickerClassName}`} />
      ))}
    />
  );
}
