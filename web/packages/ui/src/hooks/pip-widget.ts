"use client";

import type { AppBridge, PipWidget } from "@javadaba/sdk";
import { useEffect } from "react";

type PipBridge = Pick<AppBridge, "setPip">;

/** Each app owns its channel, including when multiple apps render in the same page. */
export function createPipChannel() {
  let attachedBridge: PipBridge | null = null;
  let currentWidget: PipWidget | null = null;

  function attachPipBridge(nextBridge: PipBridge | null | undefined): () => void {
    attachedBridge = nextBridge ?? null;
    attachedBridge?.setPip(currentWidget);
    return () => {
      attachedBridge?.setPip(null);
      attachedBridge = null;
    };
  }

  function usePipWidget(widget: PipWidget | null): void {
    const serializedWidget = JSON.stringify(widget);
    useEffect(() => {
      currentWidget = JSON.parse(serializedWidget) as PipWidget | null;
      attachedBridge?.setPip(currentWidget);
      return () => {
        currentWidget = null;
        attachedBridge?.setPip(null);
      };
    }, [serializedWidget]);
  }

  return { attachPipBridge, usePipWidget };
}
