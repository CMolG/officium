import type { Metadata } from "next";

import { DemoBoardSurface } from "../../components/demo/DemoBoardSurface";

export const metadata: Metadata = {
  title: "Officium demo",
  description: "Try the Officium backlog board in your browser. Nothing is saved and no account is needed.",
  robots: { index: false, follow: true },
};

export default function DemoPage() {
  return <DemoBoardSurface />;
}
