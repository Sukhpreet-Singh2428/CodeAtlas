package com.codeatlas.core.graph;

/**
 * Uniquely identifies a directed edge pair (source -> target) in the dependency graph.
 * Semantics: source imports/depends on target.
 */
public record EdgeKey(String sourceId, String targetId) {
    public EdgeKey {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank");
        }
        if (targetId == null || targetId.isBlank()) {
            throw new IllegalArgumentException("targetId must not be blank");
        }
    }
}
