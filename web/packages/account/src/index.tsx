export { storageState, type StorageState } from "./storage-state";
export { claimInboxToasts, useAuthSession, type JavadabaSession } from "./session";
export { AccountForm } from "./AccountForm";
export { AccountMenuActions } from "./AccountMenuActions";
export { AccountMenuRow } from "./AccountMenuRow";
export { RecordAppOpen } from "./RecordAppOpen";
export { SignedOutGate } from "./SignedOutGate";

/** Local has no ad campaigns: nothing rides along with a sign-in. */
export function campaignQuery(_search: string): string {
  return "";
}
