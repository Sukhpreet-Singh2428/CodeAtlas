package com.codeatlas.core.resolver;

import java.util.List;

/**
 * Full syntax-level result for one JS/TS source file produced by the parser adapter.
 */
public record ParsedFileResult(
        String relativePath,
        ParseStatus parseStatus,
        int lineCount,
        long sizeBytes,
        String contentHash,
        List<ParsedExport> exports,
        List<ParsedImport> imports,
        List<ParsedIssue> issues
) {
    public ParsedFileResult {
        exports = exports == null ? List.of() : List.copyOf(exports);
        imports = imports == null ? List.of() : List.copyOf(imports);
        issues = issues == null ? List.of() : List.copyOf(issues);
        contentHash = contentHash == null ? "" : contentHash;
    }
}
