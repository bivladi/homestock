import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react()],
  // Traefik sends the browser's pages here (deploy/compose/compose.yaml). Fail rather than move.
  server: { port: 5173, strictPort: true },
  test: {
    environment: "jsdom",
    setupFiles: ["./src/testing/test-setup.ts"],
  },
});
