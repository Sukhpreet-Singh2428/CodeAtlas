package com.codeatlas.core.resolver;

/**
 * Diagnostic issue emitted during parsing, resolution, or archive discovery.
 */
public record ParsedIssue(
        String type,
        String severity,
        String filePath,
        int line,
        int column,
        String message
) {
}
