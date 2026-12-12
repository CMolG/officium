import { fileURLToPath } from "node:url";
// @ts-expect-error -- no @types/babel__core in the catalog; only this config uses it
import { transformAsync } from "@babel/core";
import react from "@vitejs/plugin-react";
import { defineConfig, type Plugin } from "vitest/config";

// Two tiers in one config. `src/**/*.test.ts` runs on node: the pure reading of the API's answers and the
// logic modules. `src/**/*.test.tsx` runs on jsdom (`// @vitest-environment jsdom` in each file) with the React
// Compiler on: production compiles these components, so the tests run the compiled ones. They prove behavior a
// rule decides, never layout or focus, which jsdom cannot prove and stay in the browser suite.
const reactCompiler: Plugin = {
  name: "officium-react-compiler",
  enforce: "pre",
  async transform(code, id) {
    if (!/\.tsx$/.test(id) || id.includes("node_modules")) return null;
    const result = await transformAsync(code, {
      filename: id,
      babelrc: false,
      configFile: false,
      sourceMaps: true,
      parserOpts: { plugins: ["typescript", "jsx"] },
      plugins: [["babel-plugin-react-compiler", {}]],
    });
    return result?.code ? { code: result.code, map: result.map } : null;
  },
};

export default defineConfig({
  plugins: [reactCompiler, react()],
  resolve: {
    alias: {
      "@": fileURLToPath(new URL("./src", import.meta.url)),
    },
  },
  test: {
    environment: "node",
    setupFiles: ["./vitest.setup.ts"],
    include: ["src/**/*.test.{ts,tsx}"],
    css: false,
  },
});
