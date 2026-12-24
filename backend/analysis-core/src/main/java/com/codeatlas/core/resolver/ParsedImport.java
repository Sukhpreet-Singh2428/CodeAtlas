package com.codeatlas.core.resolver;

import com.codeatlas.core.graph.DependencyKind;

/**
 * Normalized import/export/require fact extracted from a single AST node.
 */
public record ParsedImport(
        String specifier,
        DependencyKind kind,
        boolean typeOnly,
        boolean dynamic,
        boolean isStatic,
        int line,
        int column
) {
}
