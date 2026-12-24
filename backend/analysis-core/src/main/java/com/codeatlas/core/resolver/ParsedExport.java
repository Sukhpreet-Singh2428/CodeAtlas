package com.codeatlas.core.resolver;

/**
 * Normalized export declaration extracted from a JS/TS source file.
 */
public record ParsedExport(
        String name,
        String kind,
        int line,
        int column
) {
}
