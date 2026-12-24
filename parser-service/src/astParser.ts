import { parse, type ParserOptions, type ParserPlugin } from "@babel/parser";

// ES2020-2024 syntax (dynamic import, optional chaining, nullish coalescing,
// class properties/private fields, top-level await, export * as ns, import attributes)
// is enabled by default in current @babel/parser releases.
const BASE_PLUGINS: ParserPlugin[] = [
  "exportDefaultFrom",
  "decorators-legacy",
];

function isTypeScriptExtension(ext: string): boolean {
  const lower = ext.toLowerCase();
  return lower === ".ts" || lower === ".tsx" || lower === ".mts" || lower === ".cts";
}

function allowsJsx(ext: string): boolean {
  const lower = ext.toLowerCase();
  return lower === ".jsx" || lower === ".tsx" || lower === ".js" || lower === ".mjs" || lower === ".cjs";
}

export function buildParserOptions(extension: string, errorRecovery: boolean): ParserOptions {
  const plugins: ParserPlugin[] = [...BASE_PLUGINS];
  if (isTypeScriptExtension(extension)) {
    plugins.push("typescript");
  }
  if (allowsJsx(extension)) {
    plugins.push("jsx");
  }
  return {
    sourceType: "unambiguous",
    allowReturnOutsideFunction: true,
    allowAwaitOutsideFunction: true,
    allowSuperOutsideMethod: true,
    allowUndeclaredExports: true,
    errorRecovery,
    plugins,
  };
}

export function parseAst(source: string, extension: string, errorRecovery: boolean) {
  const options = buildParserOptions(extension, errorRecovery);
  return parse(source, options);
}
