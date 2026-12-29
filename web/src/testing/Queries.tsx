import { QueryClientProvider } from "@tanstack/react-query";
import { type ReactNode, useState } from "react";

import { newQueryClient } from "../shared/queries";

/** What App gives every page. Each test starts with nothing loaded. */
export function Queries({ children }: { children: ReactNode }) {
  const [client] = useState(newQueryClient);
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}
