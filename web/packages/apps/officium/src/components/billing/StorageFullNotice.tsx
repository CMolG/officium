"use client";

import { Link } from "@javadaba/ui/navigation";

import { configurationPath } from "../../lib/configuration/places";
import { useStorageFullCopy } from "../../lib/billing/use-storage-full-copy";
import { StorageFullLine } from "./StorageFullLine";

/**
 * The line a refusal for a full allowance ends in, wherever it shows ([[JAVA-1008]]): the one sentence and the
 * one action when the person can buy room, else (a member) the way to see what takes the space.
 */
export function StorageFullNotice({ projectId, placement }: { projectId: string; placement: string }) {
  const copy = useStorageFullCopy(projectId);
  if (copy.action) return <StorageFullLine copy={copy} placement={placement} />;
  return (
    <Link href={configurationPath("documentation", projectId)} className="font-medium underline underline-offset-2">
      See what takes the space
    </Link>
  );
}
