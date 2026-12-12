import { historySeries, type HistoryEntry } from "../../lib/systema/verdicts";

const W = 320;
const H = 120;
const PAD = 16;
// Five slots for the five domains, real tokens only. Color is never the only channel: each slot also has a dash pattern and a marker shape.
const SLOTS = [
  { color: "var(--jd-accent)", dash: undefined, shape: "circle" },
  { color: "var(--jd-ok)", dash: "6 3", shape: "square" },
  { color: "var(--jd-warn)", dash: "2 3", shape: "triangle" },
  { color: "var(--jd-info)", dash: "8 3 2 3", shape: "diamond" },
  { color: "var(--jd-ink)", dash: "1 3", shape: "cross" },
] as const;

type Shape = (typeof SLOTS)[number]["shape"];

/** A marker centered on (cx, cy); a plain function, not a component, so the file keeps one. */
function marker(shape: Shape, cx: number, cy: number, key: string | number) {
  const r = 3.5;
  if (shape === "circle") return <circle key={key} cx={cx} cy={cy} r={r} fill="currentColor" />;
  if (shape === "square") return <rect key={key} x={cx - r} y={cy - r} width={2 * r} height={2 * r} fill="currentColor" />;
  if (shape === "triangle") return <polygon key={key} points={`${cx},${cy - r} ${cx + r},${cy + r} ${cx - r},${cy + r}`} fill="currentColor" />;
  if (shape === "diamond") return <polygon key={key} points={`${cx},${cy - r} ${cx + r},${cy} ${cx},${cy + r} ${cx - r},${cy}`} fill="currentColor" />;
  return <path key={key} d={`M${cx - r},${cy - r}L${cx + r},${cy + r}M${cx - r},${cy + r}L${cx + r},${cy - r}`} stroke="currentColor" strokeWidth={2} />;
}

/** Each domain's score per merged branch, oldest to newest. The table beside it is the accessible reading. */
export function HistoryChart({ entries, label }: { entries: HistoryEntry[]; label: string }) {
  const series = historySeries(entries);
  const count = Math.max(1, ...series.map((s) => s.points.length));
  const x = (i: number) => PAD + (count === 1 ? (W - 2 * PAD) / 2 : (i * (W - 2 * PAD)) / (count - 1));
  const y = (score: number) => H - PAD - (score / 100) * (H - 2 * PAD);
  return (
    <figure className="m-0 flex flex-col gap-1" data-testid="history-chart">
      <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={label} className="h-auto w-full max-w-md text-[color:var(--jd-ink)]">
        <line x1={PAD} x2={W - PAD} y1={H - PAD} y2={H - PAD} stroke="currentColor" strokeOpacity={0.3} />
        {series.map((s, k) => {
          const slot = SLOTS[k % SLOTS.length];
          return (
            <g key={s.domain} data-testid="history-series" style={{ color: slot.color }}>
              <polyline fill="none" stroke="currentColor" strokeWidth={2} strokeDasharray={slot.dash} points={s.points.map((p, i) => `${x(i)},${y(p)}`).join(" ")} />
              {s.points.map((p, i) => marker(slot.shape, x(i), y(p), i))}
            </g>
          );
        })}
      </svg>
      <figcaption className="flex flex-row flex-wrap gap-3 text-sm text-[color:var(--jd-ink)]">
        {series.map((s, k) => {
          const slot = SLOTS[k % SLOTS.length];
          return (
            <span key={s.domain} className="flex flex-row items-center gap-1">
              <svg width={28} height={10} viewBox="0 0 28 10" aria-hidden="true" style={{ color: slot.color }}>
                <line x1={0} x2={28} y1={5} y2={5} stroke="currentColor" strokeWidth={2} strokeDasharray={slot.dash} />
                {marker(slot.shape, 14, 5, "m")}
              </svg>
              {s.domain}
            </span>
          );
        })}
      </figcaption>
    </figure>
  );
}
