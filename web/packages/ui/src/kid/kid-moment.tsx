"use client";

import type { Ref } from "react";
import { useKidMoment } from "./store";
import { KidMomentCard } from "./kid-moment-card";

/** A new moment starts with fresh pointer and focus holds. */
export function KidMomentHost({ closeLabel, ref }: { closeLabel: string; ref?: Ref<HTMLDivElement> }) {
  const moment = useKidMoment();
  return moment ? <KidMomentCard key={moment.id} moment={moment} closeLabel={closeLabel} ref={ref} /> : null;
}
