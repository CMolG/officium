import { LoadingRegion, Skeleton } from "@javadaba/ui";

/**
 * `/app/**` renders per request (the release gate, `layout.tsx`), and without a loading boundary
 * a click waits for that render before anything moves: on a slow server the sidebar looked dead
 * (JAVA-78). With this one, Next prefetches it and the navigation commits at once -- the URL and
 * the sidebar's current mark change, and the page shows this until its render arrives.
 *
 * A route boundary does not know which page is coming, so it keeps no final geometry (JAVA-1632):
 * generic bones under one status, and each page then paints its own region skeletons.
 */
export default function Loading() {
  return (
    <LoadingRegion loading label="Loading…" className="flex flex-col gap-3 px-4 py-6 sm:px-6" fallbackClassName="flex flex-col gap-3">
      <Skeleton className="h-6 w-48" />
      <Skeleton shape="block" className="h-24 w-full" />
      <Skeleton shape="block" className="h-24 w-full" />
    </LoadingRegion>
  );
}
