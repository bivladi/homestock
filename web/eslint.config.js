import js from "@eslint/js";
import reactHooks from "eslint-plugin-react-hooks";
import { defineConfig } from "eslint/config";
import globals from "globals";
import tseslint from "typescript-eslint";

/** Refuses imports whose path matches. A later block replaces an earlier one for the same file. */
function refuseImports(files, regex, message) {
  return {
    files: [files],
    rules: { "no-restricted-imports": ["error", { patterns: [{ regex, message }] }] },
  };
}

export default defineConfig(
  { ignores: ["dist", "src/generated"] },
  js.configs.recommended,
  {
    files: ["**/*.{ts,tsx}"],
    extends: [tseslint.configs.strictTypeChecked, reactHooks.configs.flat.recommended],
    languageOptions: {
      globals: globals.browser,
      parserOptions: {
        projectService: true,
        tsconfigRootDir: import.meta.dirname,
      },
    },
  },
  {
    // Files of other kinds would escape every rule here.
    files: ["src/**/*.{js,jsx,mjs,cjs,mts,cts}"],
    rules: {
      "no-restricted-syntax": [
        "error",
        { selector: "Program", message: "Write TypeScript, in a .ts or .tsx file." },
      ],
    },
  },
  {
    // no-restricted-imports sees only import and export statements. Before the next block, which
    // replaces this rule for files in a wrong place.
    files: ["src/{shared,features}/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-syntax": [
        "error",
        {
          selector: "ImportExpression, TSImportType",
          message: "Use an import statement, so lint can check it. Load pages on demand in app.",
        },
      ],
    },
  },
  {
    // A file anywhere else would escape the rules below.
    files: ["src/**/*.{ts,tsx}"],
    ignores: ["src/main.tsx", "src/app/*", "src/features/*/*", "src/shared/*", "src/testing/*"],
    rules: {
      "no-restricted-syntax": [
        "error",
        { selector: "Program", message: "Put this file in app, a feature, shared or testing." },
      ],
    },
  },
  refuseImports(
    "src/shared/**/*.{ts,tsx}",
    "/(app|features)/",
    "shared must not use app or a feature.",
  ),
  refuseImports(
    "src/features/**/*.{ts,tsx}",
    "/(app|features)/|^(\\./)*\\.\\./(?!\\.\\./)",
    "A feature uses only itself and shared.",
  ),
  refuseImports(
    "src/features/households/**/*.{ts,tsx}",
    "/(app|features)/|^(\\./)*\\.\\./(?!\\.\\./|members/|invitations/|inventory/)",
    "households uses only itself, members, invitations, inventory and shared.",
  ),
);
