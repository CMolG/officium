"use client";

import dynamic from "next/dynamic";

import { MapLoading } from "./MapLoading";

/** The map and, beside it (below on a phone), what the selected node is. xyflow measures the DOM: client only. */
export const SystemMap = dynamic(() => import("./MapStage").then((m) => m.MapStage), { ssr: false, loading: () => <MapLoading /> });
