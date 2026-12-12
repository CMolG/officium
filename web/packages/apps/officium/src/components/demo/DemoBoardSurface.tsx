"use client";

import { useEffect, useState } from "react";
import { track } from "@javadaba/analytics";
import { useVisualPerformance } from "@javadaba/ui/hooks";

import { enterDemoBackend, leaveDemoBackend } from "../../lib/backlog/backend-scope";
import type { InMemoryBacklogRepository } from "../../lib/backlog/memory-repository";
import { Board } from "../backlog/Board";
import { DemoHostContext } from "../backlog/board/board-host";
import { DemoBanner } from "./DemoBanner";
import { useDemoReplay } from "./use-demo-replay";

interface Demo {
  repository: InMemoryBacklogRepository;
  projectId: string;
}

/** A fresh seeded repository. `import()` keeps the seed out of every other route's initial chunks. */
async function freshDemo(): Promise<Demo> {
  const { InMemoryBacklogRepository: Repo, DEFAULT_PROJECT_ID } = await import("../../lib/backlog/memory-repository");
  // No agent is seeded as working: nothing on this route claims one until the visitor starts the replay.
  const repository = new Repo({ agentWork: false });
  // Entered BEFORE the board renders: the card modal's singletons read the scope.
  enterDemoBackend(repository);
  return { repository, projectId: DEFAULT_PROJECT_ID };
}

/**
 * `/demo`: the real `Board` over a per-tab in-memory repository, no account and no `/api` call.
 */
export function DemoBoardSurface() {
  const [demo, setDemo] = useState<Demo | null>(null);
  const { phase, start } = useDemoReplay(demo?.repository ?? null);
  const { mode } = useVisualPerformance();

  useEffect(() => {
    let cancelled = false;
    void freshDemo().then((loaded) => {
      if (cancelled) return;
      setDemo(loaded);
      track("demo_opened");
    });
    return () => {
      cancelled = true;
      leaveDemoBackend();
    };
  }, []);

  const replay = async () => {
    // A finished run starts again from a clean seed; a first run plays on what is on screen.
    let target = demo;
    if (phase === "done" || !target) {
      target = await freshDemo();
      setDemo(target);
    }
    track("demo_replay_started");
    start(target.repository, target.projectId);
  };

  return (
    <DemoHostContext.Provider value>
      {/* JDB-238 / JAVA-418: `/demo` mounts `Board` outside `AppShellClient`, so it stamps the capability itself. */}
      <div className="flex h-dvh flex-col" data-capability={mode}>
        <DemoBanner phase={phase} onReplay={() => void replay()} />
        <div className="min-h-0 flex-1">
          {demo ? <Board projectId={demo.projectId} repository={demo.repository} /> : null}
        </div>
      </div>
    </DemoHostContext.Provider>
  );
}
