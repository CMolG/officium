import { Text } from "@javadaba/ui";

import { useCopy } from "../../lib/i18n/use-copy";
import { measuredScores, type Baseline } from "../../lib/systema/control-branches";

/** One baseline in words: scores only where something was measured, otherwise why there is none. */
export function BaselineLine({ baseline }: { baseline: Baseline }) {
  const copy = useCopy().systema.baseline;
  const scores = measuredScores(baseline);
  let line: string;
  if (baseline.state === "none") line = copy.none;
  else if (baseline.state === "running") line = copy.running;
  else if (baseline.state === "failed") line = copy.failed(baseline.reason);
  else if (scores.length === 0) line = copy.notMeasured;
  else line = copy.scores(scores.map((s) => `${s.domain} ${s.score}`).join(", "));
  return (
    <Text className="text-sm" data-testid="baseline">
      {line}
    </Text>
  );
}
