import { createContext } from "react";

/**
 * True inside the public demo (`/demo`): the board runs over a per-tab in-memory repository, so
 * everything that leads into the signed-in app (search, projects, Autoloop, deep links) is held
 * back, the way it is inside the product page's Theater.
 */
export const DemoHostContext = createContext(false);
