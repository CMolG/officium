/** What a Systema view draws: decided from the answer alone, so the four states are pinned without a browser. */
export type ViewState = "loading" | "error" | "empty" | "populated";

export type Answer<T> = { status: "loading" } | { status: "error" } | { status: "ready"; value: T[] };

export function viewState<T>(answer: Answer<T>): ViewState {
  if (answer.status !== "ready") return answer.status;
  return answer.value.length === 0 ? "empty" : "populated";
}
