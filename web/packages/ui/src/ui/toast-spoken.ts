import type { Announcement } from "./toast-announcements";
import type { ToastItem } from "./toast-store";

/**
 * What TalkBack says for a toast (JAVA-1900): the web's sentence, then the action's label, so a
 * person who hears "Deleted. Undo" knows there is something to press. Pure, so it is tested in node.
 */
export function spokenToast(announcement: Announcement, item: Pick<ToastItem, "action" | "cancel"> | undefined): string {
  const labels = [item?.cancel?.label, item?.action?.label].filter(Boolean);
  return labels.length > 0 ? `${announcement.text}. ${labels.join(". ")}` : announcement.text;
}
