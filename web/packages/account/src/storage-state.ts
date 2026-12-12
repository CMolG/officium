/** How full a storage allowance is: the four states every product and the account page draw. */
export type StorageState = "ok" | "70" | "90" | "full";

/** Where the warnings begin, as a share of the allowance. The only place these two numbers are written. */
export const WARN_AT = 0.7;
export const URGENT_AT = 0.9;

/** The state of `used` bytes against `total`: nothing under 70 %, then 70, 90 and full. No total, no warning. */
export function storageState(used: number, total: number): StorageState {
  if (!(total > 0)) return "ok";
  const share = used / total;
  if (share >= 1) return "full";
  if (share >= URGENT_AT) return "90";
  return share >= WARN_AT ? "70" : "ok";
}
