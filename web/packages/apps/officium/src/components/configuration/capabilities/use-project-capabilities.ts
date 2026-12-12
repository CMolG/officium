import { useEffect, useState } from "react";
import { messageOf } from "../../../lib/configuration/project-api";
import {
  listProjectCapabilities,
  type ProjectCapability,
} from "../../../lib/configuration/project-capabilities";

export function useProjectCapabilities(projectId: string) {
  const [items, setItems] = useState<ProjectCapability[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let live = true;
    listProjectCapabilities(projectId).then(
      (result) => {
        if (live) {
          setItems(result.items);
          setError(null);
        }
      },
      (failure) => {
        if (live) setError(messageOf(failure));
      },
    );
    return () => {
      live = false;
    };
  }, [projectId, attempt]);
  return { items, setItems, error, retry: () => setAttempt((n) => n + 1) };
}
