/*
 * A click on the dim nudges the bubble (Library 15): two 4 px shakes in 160 ms. With reduced motion
 * the Next ring brightens for 600 ms instead. A counter attribute records each nudge, so two quick
 * clicks replay it and a test can read it.
 */

const SHAKE = [
  { translate: "0 0" },
  { translate: "4px 0" },
  { translate: "-4px 0" },
  { translate: "4px 0" },
  { translate: "0 0" },
];

function reducedMotion(): boolean {
  return typeof matchMedia === "function" && matchMedia("(prefers-reduced-motion: reduce)").matches;
}

export function nudgeTourCard(): void {
  const card = document.querySelector<HTMLElement>("[data-jd-tour-card]");
  if (!card) return;
  card.setAttribute("data-jd-tour-nudge", String(Number(card.getAttribute("data-jd-tour-nudge") ?? "0") + 1));
  if (typeof card.animate !== "function") return;
  if (!reducedMotion()) {
    card.animate(SHAKE, { duration: 160, easing: "linear" });
    return;
  }
  const ring = "0 0 0 3px var(--jd-ring, #ffffff)";
  card
    .querySelector<HTMLElement>("[data-jd-tour-next]")
    ?.animate([{ boxShadow: ring }, { boxShadow: ring }], { duration: 600 });
}
