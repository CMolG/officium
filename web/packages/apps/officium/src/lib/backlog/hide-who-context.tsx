"use client";

import { createContext, useContext } from "react";

/**
 * Whether the current surface hides assignees and who did the work. The surface supplies the
 * value from its access check. Surfaces without a provider show these fields.
 */
const HideWhoContext = createContext(false);

export const HideWhoProvider = HideWhoContext.Provider;
export const useHideWho = () => useContext(HideWhoContext);
