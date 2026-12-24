package com.codeatlas.core.graph;

/**
 * Classification of an import specifier after Java dependency resolution.
 */
public enum ResolutionStatus {
    RESOLVED,
    EXTERNAL,
    UNRESOLVED,
    UNSUPPORTED_DYNAMIC
}
