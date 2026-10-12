import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { defineConfig, type Plugin } from "vite";
import react from "@vitejs/plugin-react";

const stylesDir = fileURLToPath(new URL("./src/hosanna/styles/", import.meta.url));

/**
 * Hosanna keeps each theme's system tokens in one declaration-only partial.
 * This splices them into their selectors, so the explicit light theme and
 * the prefers-color-scheme fallback come from the same source.
 */
function hosannaThemes(): Plugin {
  return {
    name: "hosanna-themes",
    enforce: "pre",
    transform(code, id) {
      if (!id.endsWith("/hosanna/styles/themes.css")) return null;
      const out = code.replace(/\/\*\s*@splice\s+([\w-]+)\s*\*\//g, (_, name: string) => {
        const file = `${stylesDir}_theme-${name}.css`;
        this.addWatchFile(file);
        return readFileSync(file, "utf8");
      });
      return { code: out, map: null };
    },
  };
}

export default defineConfig({
  plugins: [hosannaThemes(), react()],
  clearScreen: false,
  server: {
    port: 5173,
    strictPort: true,
    proxy: { "/__engine": "http://127.0.0.1:5174" },
  },
  build: {
    target: "safari15",
    outDir: "dist",
    emptyOutDir: true,
  },
});
