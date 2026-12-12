import { useTrayClearance } from "../use-bottom-reserve";
import { kit } from "./tray-test-kit";

export function Consumer({ active = true, width, gutter }: { active?: boolean; width?: number; gutter?: number }) {
  kit.renders += 1;
  return <output data-testid="clearance">{useTrayClearance(active, width, gutter)}</output>;
}
