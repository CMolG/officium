import { Skeleton } from "@javadaba/ui";

/** The sidebar's project tree while it loads: rows at the tree's own row height, so the list lands in place. */
export function SidebarProjectsSkeleton() {
  return (
    <div className="flex flex-col gap-0.5">
      {[0, 1, 2, 3].map((project) => (
        <Skeleton key={project} shape="block" className="h-11 w-full" />
      ))}
    </div>
  );
}
