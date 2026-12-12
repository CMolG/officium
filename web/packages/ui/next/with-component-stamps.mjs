// The one place every next.config gets component stamping from (JAVA-1092):
//   export default withComponentStamps(nextConfig);
// scripts/test/component-stamps.test.mjs fails when a next.config does not use it.
import { createRequire } from "node:module";
import { dirname } from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const here = dirname(fileURLToPath(import.meta.url));
const repoRoot = dirname(dirname(dirname(here)));

// The e2e coverage build (JAVA-2728): the environment alone turns on browser source maps and nothing else. The
// React Compiler stays as the app set it (ADR 0007, JAVA-2943): a build measured with it off behaves differently.
// A map then ends at the compiler's output; scripts/lib/e2e-compiler-stage.cjs puts those lines back on disk.
// Without the variable the config is exactly what the caller passed in, stamps aside.
const e2eSourceMaps = () => (process.env.NEXT_E2E_SOURCEMAPS === "1" ? { productionBrowserSourceMaps: true } : {});

// Pages rendered at runtime (ISR) and cached fetches stay in Next's bounded in-memory LRU and are never
// written to disk. On disk they had no eviction at all: measured 2026-12-09 in production, curriculum held
// 33,568 /jobs pages (7.2 GB, 134k files) plus a 454 MB fetch cache, sonus 5.8 GB of station pages, many of
// them for offers the API's retention had already deleted. Their inodes also pinned 0.6 GB of kernel slab
// per container, which kept ContainerNearMemoryLimit firing for weeks (JAVA-3093). Pages prerendered at
// build time are still read from disk; only runtime writes stop.
const boundedIsrCache = (experimental) => ({ ...experimental, isrFlushToDisk: false });

export function withComponentStamps(config) {
  const rules = config.turbopack?.rules ?? {};
  const stamp = {
    loader: require.resolve("./component-stamp-loader.cjs"),
    options: { root: repoRoot },
  };
  // Webpack builds (`next build --webpack`, the landing's dev server) do not read turbopack.rules.
  const webpack = (webpackConfig, context) => {
    const base = config.webpack ? config.webpack(webpackConfig, context) : webpackConfig;
    base.module.rules.push({ test: /\.tsx$/, exclude: /node_modules/, use: [stamp] });
    return base;
  };
  return {
    ...config,
    ...e2eSourceMaps(),
    experimental: boundedIsrCache(config.experimental),
    webpack,
    turbopack: {
      ...config.turbopack,
      rules: {
        ...rules,
        "*.tsx": {
          condition: { not: "foreign" },
          loaders: [...(rules["*.tsx"]?.loaders ?? []), stamp],
        },
      },
    },
  };
}
