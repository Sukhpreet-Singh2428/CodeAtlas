import { readFile } from "node:fs/promises";
import { pathToFileURL } from "node:url";
import { parseSource } from "./extractor.js";
import {
  PARSER_SCHEMA_VERSION,
  SUPPORTED_EXTENSIONS,
  type FileParseResult,
  type ParseBatchRequest,
  type ParseBatchResponse,
  type ParserModuleInfo,
} from "./types.js";

export { PARSER_SCHEMA_VERSION, SUPPORTED_EXTENSIONS, parseSource };
export type { ParserModuleInfo, ParseBatchRequest, ParseBatchResponse, FileParseResult };

export function getParserModuleInfo(): ParserModuleInfo {
  return {
    name: "codeatlas-parser-service",
    schemaVersion: PARSER_SCHEMA_VERSION,
    supportedExtensions: SUPPORTED_EXTENSIONS,
  };
}

export async function processBatch(request: ParseBatchRequest): Promise<ParseBatchResponse> {
  if (request.schemaVersion !== PARSER_SCHEMA_VERSION) {
    throw new Error(`Unsupported schemaVersion '${String(request.schemaVersion)}'. Expected '${PARSER_SCHEMA_VERSION}'.`);
  }
  if (!Array.isArray(request.files)) {
    throw new Error("Batch request 'files' field must be an array.");
  }

  const options = request.options ?? { errorRecovery: true, includeExports: true };
  const results: FileParseResult[] = [];

  for (const file of request.files) {
    if (!file || typeof file.relativePath !== "string" || typeof file.absolutePath !== "string") {
      results.push({
        relativePath: typeof file?.relativePath === "string" ? file.relativePath : "<invalid>",
        parseStatus: "FAILED",
        lineCount: 0,
        exports: [],
        imports: [],
        issues: [
          {
            type: "INVALID_FILE_INPUT",
            severity: "ERROR",
            line: 0,
            column: 0,
            message: "File entry must specify string relativePath and absolutePath.",
          },
        ],
      });
      continue;
    }

    let source: string;
    try {
      source = await readFile(file.absolutePath, "utf8");
    } catch (err) {
      const readErr = err as { message?: string };
      results.push({
        relativePath: file.relativePath,
        parseStatus: "FAILED",
        lineCount: 0,
        exports: [],
        imports: [],
        issues: [
          {
            type: "FILE_READ_ERROR",
            severity: "ERROR",
            line: 0,
            column: 0,
            message: readErr.message ?? "Unable to read source file.",
          },
        ],
      });
      continue;
    }

    results.push(parseSource(file.relativePath, file.extension ?? "", source, options));
  }

  return {
    schemaVersion: PARSER_SCHEMA_VERSION,
    results,
  };
}

async function readStdin(): Promise<string> {
  const chunks: Buffer[] = [];
  for await (const chunk of process.stdin) {
    chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
  }
  return Buffer.concat(chunks).toString("utf8");
}

async function main(): Promise<void> {
  const raw = await readStdin();
  if (raw.trim().length === 0) {
    throw new Error("Expected JSON ParseBatchRequest on stdin.");
  }
  const parsed = JSON.parse(raw) as ParseBatchRequest;
  const response = await processBatch(parsed);
  process.stdout.write(JSON.stringify(response));
}

const isEntrypoint = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isEntrypoint) {
  main().catch((err: unknown) => {
    const message = err instanceof Error ? err.message : String(err);
    process.stderr.write(`codeatlas-parser-service error: ${message}\n`);
    process.exitCode = 1;
  });
}
