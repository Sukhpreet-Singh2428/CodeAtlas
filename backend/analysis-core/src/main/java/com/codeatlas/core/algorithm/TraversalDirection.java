package com.codeatlas.core.algorithm;

/**
 * Selects which adjacency list to traverse on a {@link com.codeatlas.core.graph.DependencyGraph}.
 */
public enum TraversalDirection {
    /** Follows outgoing edges ({@code A -> B}: files {@code A} imports). */
    FORWARD,
    /** Follows incoming edges ({@code B <- A}: files that import {@code B}). */
    REVERSE
}
