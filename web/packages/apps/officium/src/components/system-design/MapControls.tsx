"use client";

import { usePathname, useRouter, useSearchParams } from "@javadaba/ui/navigation";
import { Text } from "@javadaba/ui";

import { LENSES, type Lens } from "../../lib/system-design/lenses";

const LENS_WORD: Record<Lens, string> = { none: "No lens", changed: "Changed", coverage: "Coverage", findings: "Findings" };
const SOURCES = [
  { id: "snapshot", word: "Code" },
  { id: "page", word: "Page" },
] as const;

function useParam(key: string) {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  const set = (value: string | null) => {
    const next = new URLSearchParams(params.toString());
    if (value) next.set(key, value);
    else next.delete(key);
    const query = next.toString();
    router.replace(query ? `${pathname}?${query}` : pathname);
  };
  return [params.get(key), set] as const;
}

const SELECT = "min-h-11 min-w-0 rounded-md border border-[color:var(--jd-line)] bg-transparent px-2 text-sm";

/** The two choices that live in the address: which map (`?source=`) and which lens over it (`?lens=`). */
export function MapControls({ lens, source, hasSnapshot }: { lens: Lens; source: "page" | "snapshot"; hasSnapshot: boolean }) {
  const [, setLens] = useParam("lens");
  const [, setSource] = useParam("source");
  return (
    <div className="flex flex-row flex-wrap items-center gap-3 px-4 sm:px-6">
      {hasSnapshot && (
        <label className="flex flex-row items-center gap-2">
          <Text className="text-sm">Map</Text>
          <select aria-label="Map source" value={source} onChange={(e) => setSource(e.target.value === "snapshot" ? null : e.target.value)} className={SELECT}>
            {SOURCES.map((s) => (
              <option key={s.id} value={s.id}>
                {s.word}
              </option>
            ))}
          </select>
        </label>
      )}
      {hasSnapshot && source === "snapshot" && (
        <label className="flex flex-row items-center gap-2">
          <Text className="text-sm">Lens</Text>
          <select aria-label="Lens" value={lens} onChange={(e) => setLens(e.target.value === "none" ? null : e.target.value)} className={SELECT}>
            {LENSES.map((l) => (
              <option key={l} value={l}>
                {LENS_WORD[l]}
              </option>
            ))}
          </select>
        </label>
      )}
    </div>
  );
}
