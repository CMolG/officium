import type { ComponentProps } from "react";
import { Link } from "@javadaba/ui/navigation";

/** The public product page mounts a demo board and rich-text editor. Load it when opened from the workspace. */
export function WorkspaceProductLink(props: ComponentProps<typeof Link>) {
  return <Link {...props} prefetch={false} />;
}
