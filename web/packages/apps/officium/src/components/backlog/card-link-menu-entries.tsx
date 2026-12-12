import type { MenuEntry } from "@javadaba/ui/feedback";
import { ExternalLink, Link2Off } from "lucide-react";

import type { LinkGroup } from "../../lib/backlog/card-link-edge";

/** The kind a link row marks itself with (`menuTarget(CARD_LINK_MENU_KIND, linkTargetId(group, key))`), and the Links section's scope answers for. */
export const CARD_LINK_MENU_KIND = "card-link";

export interface CardLinkMenuActions {
  open: (key: string) => void;
  remove: (group: LinkGroup, key: string) => void;
}

/** A link row's id in its menu target: the group and the other card's key. */
export const linkTargetId = (group: LinkGroup | "epic", key: string) => `${group}:${key}`;

/** A link row's menu: Open, and Remove link for an editor. The epic row is changed in the sidebar's Epic field, so it only opens. */
export function cardLinkEntries(targetId: string, act: CardLinkMenuActions, canEdit: boolean): MenuEntry[] {
  const split = targetId.indexOf(":");
  const group = targetId.slice(0, split) as LinkGroup | "epic";
  const key = targetId.slice(split + 1);
  const entries: MenuEntry[] = [
    { id: "open", label: `Open ${key}`, icon: <ExternalLink size={13} />, onSelect: () => act.open(key), testId: "card-link-menu-open" },
  ];
  if (canEdit && group !== "epic") {
    entries.push({
      kind: "group",
      id: "danger",
      entries: [
        { id: "remove", label: "Remove link", icon: <Link2Off size={13} />, tone: "danger", onSelect: () => act.remove(group, key), testId: "card-link-menu-remove" },
      ],
    });
  }
  return entries;
}
