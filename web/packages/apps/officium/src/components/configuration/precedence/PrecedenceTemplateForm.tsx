import { FieldError, Input, Label, Text } from "@javadaba/ui";

import { fillTemplate, isUnfilled, type PrecedenceTemplate, type RefusalTarget } from "../../../lib/configuration/precedence-templates";
import type { PrecedencePreview } from "../../../lib/configuration/precedence";
import { useCopy } from "../../../lib/i18n/use-copy";
import { PrecedenceRuleSentence } from "./PrecedenceRuleSentence";

/**
 * The chosen template: a field for each value it asks, then each rule it adds as a sentence with how many open cards it
 * catches. A refusal shows under the field or the rule it belongs to. Members get the sentences and no fields.
 */
export function PrecedenceTemplateForm({
  template,
  values,
  previews,
  refusal,
  isOwner,
  onChange,
}: {
  template: PrecedenceTemplate;
  values: Record<string, string>;
  previews: (PrecedencePreview | null)[];
  refusal: RefusalTarget | null;
  isOwner: boolean;
  onChange: (key: string, value: string) => void;
}) {
  const copy = useCopy().configuration.precedenceTemplates;
  const filled = fillTemplate(template, values);
  return (
    <div className="flex min-w-0 flex-col gap-4">
      {isOwner &&
        template.placeholders.map((p) => {
          const own = refusal?.kind === "field" && refusal.key === p.key ? refusal.message : null;
          const shown = previews.flatMap((pv, at) => (filled[at] && pv && pv.refusals.length > 0 && template.rules[at]?.match.epics.some((e) => e.includes(p.key)) ? pv.refusals : []));
          const message = own ?? shown[0]?.message ?? null;
          return (
            <div key={p.key} id={`tpl-${p.key}-box`} className="flex min-w-0 flex-col gap-1.5">
              <Label htmlFor={`tpl-${p.key}`}>{p.label}</Label>
              <Input id={`tpl-${p.key}`} value={values[p.key] ?? ""} aria-describedby={message ? `tpl-${p.key}-error` : undefined} aria-invalid={message !== null} onChange={(e) => onChange(p.key, e.target.value)} />
              {message && <FieldError id={`tpl-${p.key}-error`}>{message}</FieldError>}
            </div>
          );
        })}
      <ol className="m-0 flex min-w-0 list-none flex-col gap-2 p-0" aria-label={copy.rulesLabel}>
        {filled.map((rule, at) => {
          const preview = previews[at];
          const ruleMessage = refusal?.kind === "rule" && refusal.index === at ? refusal.message : null;
          return (
            <li key={template.rules[at]!.name} aria-describedby={ruleMessage ? `tpl-rule-${at}-error` : undefined} className="flex min-w-0 flex-col gap-1 rounded-2xl bg-[color:var(--jd-card)] px-4 py-3">
              <div className="flex min-w-0 flex-row flex-wrap items-center gap-3">
                <Text className="w-5 shrink-0 text-lg font-bold">{at + 1}</Text>
                <PrecedenceRuleSentence draft={{ key: rule.name, rule, openMatches: null }} />
              </div>
              <Text className="pl-8 text-xs text-[color:var(--jd-muted)]">
                {isUnfilled(rule) ? copy.fillReason : preview === null || preview === undefined ? copy.previewLoading : preview.openMatches === 0 ? copy.previewNone : `${copy.preview(preview.openMatches)}. ${copy.previewSample(preview.sampleKeys)}`}
              </Text>
              {ruleMessage && <FieldError id={`tpl-rule-${at}-error`}>{ruleMessage}</FieldError>}
            </li>
          );
        })}
      </ol>
    </div>
  );
}
