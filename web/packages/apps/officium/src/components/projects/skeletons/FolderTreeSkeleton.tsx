import { Skeleton } from "@javadaba/ui";

/** The folder tree beside the projects home while the folders load. */
export function FolderTreeSkeleton() {
  return (
    <div className="flex flex-col gap-0.5">
      {[0, 1, 2].map((row) => (
        <Skeleton key={row} shape="block" className="h-11 w-full" />
      ))}
    </div>
  );
}
