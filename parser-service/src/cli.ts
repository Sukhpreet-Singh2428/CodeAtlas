export const PARSER_SCHEMA_VERSION = "1.0";

export const SUPPORTED_EXTENSIONS = [
  ".js",
  ".jsx",
  ".mjs",
  ".cjs",
  ".ts",
  ".tsx",
  ".mts",
  ".cts",
] as const;

export type SupportedExtension = (typeof SUPPORTED_EXTENSIONS)[number];

export interface ParserModuleInfo {
  name: string;
  schemaVersion: string;
  supportedExtensions: readonly string[];
}

export function getParserModuleInfo(): ParserModuleInfo {
  return {
    name: "codeatlas-parser-service",
    schemaVersion: PARSER_SCHEMA_VERSION,
    supportedExtensions: SUPPORTED_EXTENSIONS,
  };
}
