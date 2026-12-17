import { defineConfig } from "vitest/config";
import { fileURLToPath } from "node:url";

export default defineConfig({
  resolve: { alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) } },
  test: { environment: "node", include: ["architecture.test.ts", "build-env.test.ts", "src/application/**/*.test.ts", "src/domain/**/*.test.ts", "src/infrastructure/**/*.test.ts", "src/ui/**/*.test.ts"] },
});
