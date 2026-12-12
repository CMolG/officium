"use client";

import { useAuthSession } from "@javadaba/account";

import { usesMemoryBackend } from "./backend-scope";
import { YOU as CURRENT_USER } from "./memory-people";

/**
 * Who is looking: the ecosystem session's account, or the mock backend's one person (it has no
 * session to ask). Undefined while nobody is known, which no card treats as its assignee.
 */
export function useCurrentAccountId(): string | undefined {
  const { session } = useAuthSession();
  return session?.accountId ?? (usesMemoryBackend() ? CURRENT_USER.accountId : undefined);
}
