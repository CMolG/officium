/** Something is open that a tour must not cover. */
const BUSY =
  "dialog[open], [role='dialog']:not(dialog, [data-jd-tour-card]), "
  + "[role='alertdialog']:not(dialog), [role='menu'], [data-release-gate]";
// Controlled editors can report an unsaved draft through the design system's existing save status.
const UNSAVED = "[data-jd-component='SaveStatus']:not([data-locally-saved]):is([data-state='pending'], [data-state='saving'], [data-state='offline'], [data-state='failed'])";
const FIELDS =
  ":is(textarea, select, input:not([type='hidden'], [type='button'], [type='submit'], [type='reset'], [type='image']))"
  + ":not(:disabled, [readonly])";

type Field = HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement;

function isUnsaved(field: Field): boolean {
  if (field instanceof HTMLSelectElement) {
    const options = Array.from(field.options);
    if (field.multiple) return options.some((option) => option.selected !== option.defaultSelected);

    // A single select resets to the last explicit default, or its first enabled option in a drop-down.
    const fallback = field.size <= 1 ? options.findIndex((option) => !option.matches(":disabled")) : -1;
    const savedIndex = options.reduce((last, option, index) => option.defaultSelected ? index : last, -1);
    return field.selectedIndex !== (savedIndex < 0 ? fallback : savedIndex);
  }
  if (field instanceof HTMLInputElement) {
    if (field.type === "checkbox" || field.type === "radio") return field.checked !== field.defaultChecked;
    if (field.type === "file") return Boolean(field.files?.length);
    if (field.validity.badInput) return true;
    if (field.value === field.defaultValue) return false;

    // Let the browser normalize the saved value, including implicit color and range defaults.
    const saved = field.cloneNode() as HTMLInputElement;
    saved.value = field.defaultValue;
    return field.value !== saved.value;
  }
  return field.value !== field.defaultValue.replace(/\r\n?/g, "\n");
}

/** Native drafts stay unsaved when an edited field loses focus. */
export function canOpenTour(doc: Document): boolean {
  if (doc.querySelector(`${BUSY}, ${UNSAVED}`)) return false;
  const active = doc.activeElement;
  if (active instanceof HTMLElement && active.isContentEditable) return false;
  return !Array.from(doc.querySelectorAll<Field>(FIELDS)).some(
    (field) => !field.closest("[hidden]") && isUnsaved(field) && field.checkVisibility?.({ visibilityProperty: true }) !== false,
  );
}
