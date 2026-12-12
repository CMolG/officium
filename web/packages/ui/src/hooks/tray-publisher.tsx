import { useRef } from "react";

import { usePublishTrayBox } from "./use-bottom-reserve";

export function Publisher({ active = true, watch = 0, withNode = true }: { active?: boolean; watch?: number; withNode?: boolean }) {
  const ref = useRef<HTMLDivElement>(null);
  usePublishTrayBox(ref, active, watch);
  return <div ref={withNode ? ref : undefined} data-testid="tray" />;
}
