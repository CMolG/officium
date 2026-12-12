import type { Role } from "../backlog/types";
import { planHref, STORAGE_HREF } from "./plan-link";

export interface StorageFullCopy {
  /** One plain sentence: what is full, and what the plan gives. */
  sentence: string;
  /** The one action, when this viewer can buy room. A member has none: only the owner pays. */
  action?: { label: string; href: string };
}

/** Add-on blocks one subscription may carry (billing's MAX_STORAGE_UNITS), 1 GB each; the included room rides on top, so only the cap passes this. */
const ADD_ON_CAP_BYTES = 100_000_000_000;

/** Whether the plan room is the most a subscription holds. */
export const planAtCap = (planBytes: number): boolean => planBytes > ADD_ON_CAP_BYTES;

/** Whether a `storage_quota_exceeded` body says the owner already has a plan (`storage.hasPlan`). */
export function refusalHasPlan(body: unknown): boolean {
  const storage = (body as { storage?: { hasPlan?: unknown } } | null)?.storage;
  return storage?.hasPlan === true;
}

/**
 * What a full allowance says, for whoever is looking at it ([[JAVA-1008]]). The meter and every
 * refusal (a save, an import, a file, a comment) read this one function, so they cannot disagree.
 * `hasPlan` is whether the project owner's account already has a subscription.
 */
export function storageFullCopy(role: Role | null, hasPlan: boolean, atCap = false): StorageFullCopy {
  if (role !== "owner") {
    return { sentence: "The project owner's storage is full. Ask them to add storage." };
  }
  if (hasPlan && atCap) {
    return { sentence: "Your 100 GB of extra storage are full. That is the most one plan holds." };
  }
  if (hasPlan) {
    return {
      sentence: "Your 1 GB is full. Each extra GB is $1 a month.",
      action: { label: "Add storage", href: STORAGE_HREF },
    };
  }
  return {
    sentence: "Officium's 15 MB are full. Personal adds 1 GB for $4.99 a month.",
    action: { label: "Get Personal", href: planHref("personal_base_month") },
  };
}
