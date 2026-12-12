import "@testing-library/jest-dom/vitest";
import { afterEach } from "vitest";
import { cleanup } from "@testing-library/react";

// `globals: false`: testing-library's own auto-cleanup never registers, so each test starts from an empty DOM.
afterEach(() => cleanup());
