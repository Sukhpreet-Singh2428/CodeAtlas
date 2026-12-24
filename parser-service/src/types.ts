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

export type DependencyKind =
  | "ES_DEFAULT"
  | "ES_NAMED"
  | "ES_NAMESPACE"
  | "ES_SIDE_EFFECT"
  | "ES_TYPE_ONLY"
  | "RE_EXPORT_NAMED"
  | "RE_EXPORT_ALL"
  | "DYNAMIC_STATIC"
  | "DYNAMIC_COMPUTED"
  | "REQUIRE_STATIC"
  | "REQUIRE_COMPUTED";

export type ParseStatus = "PARSED" | "PARSED_WITH_WARNINGS" | "FAILED";

export type ExportKind = "NAMED" | "DEFAULT" | "NAMESPACE" | "RE_EXPORT";

export type IssueSeverity = "INFO" | "WARNING" | "ERROR";

export interface ParseBatchFileInput {
  relativePath: string;
  absolutePath: string;
  extension: string;
}

export interface ParseBatchOptions {
  errorRecovery?: boolean;
  includeExports?: boolean;
}

export interface ParseBatchRequest {
  schemaVersion: string;
  files: ParseBatchFileInput[];
  options?: ParseBatchOptions;
}

export interface ExtractedImport {
  specifier: string | null;
  kind: DependencyKind;
  isTypeOnly: boolean;
  isDynamic: boolean;
  isStatic: boolean;
  line: number;
  column: number;
}

export interface ExtractedExport {
  name: string;
  kind: ExportKind;
  line: number;
  column: number;
}

export interface ParseIssue {
  type: string;
  severity: IssueSeverity;
  line: number;
  column: number;
  message: string;
}

export interface FileParseResult {
  relativePath: string;
  parseStatus: ParseStatus;
  lineCount: number;
  exports: ExtractedExport[];
  imports: ExtractedImport[];
  issues: ParseIssue[];
}

export interface ParseBatchResponse {
  schemaVersion: string;
  results: FileParseResult[];
}

export interface ParserModuleInfo {
  name: string;
  schemaVersion: string;
  supportedExtensions: readonly string[];
}
