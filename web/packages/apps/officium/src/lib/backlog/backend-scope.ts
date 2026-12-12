import type { InMemoryBacklogRepository } from "./memory-repository";

/**
 * The demo route (`/demo`) runs the real board over a per-tab in-memory repository inside a build
 * that otherwise talks to the API. Singletons deep in the card modal read `getBacklogRepository()`
 * and `usesMemoryBackend()`, so the demo enters this scope before it renders and leaves it on
 * unmount. A `const` object and module functions, never a module `let` read inside a hook: the
 * React Compiler reorders that.
 */
const scope: { repository: InMemoryBacklogRepository | null } = { repository: null };

const BUILD_USES_MEMORY = process.env.NEXT_PUBLIC_OFFICIUM_BACKEND === "memory";

export function enterDemoBackend(repository: InMemoryBacklogRepository): void {
  scope.repository = repository;
}

export function leaveDemoBackend(): void {
  scope.repository = null;
}

export function scopedRepository(): InMemoryBacklogRepository | null {
  return scope.repository;
}

/** The build flag OR a demo scope: true wherever no API can be asked. */
export function usesMemoryBackend(): boolean {
  return BUILD_USES_MEMORY || scope.repository !== null;
}
