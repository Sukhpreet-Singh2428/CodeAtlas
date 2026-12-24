package com.codeatlas.core.graph;

import java.util.Objects;

/**
 * Preserves metadata for an individual resolved import/export statement connecting
 * {@code sourceId -> targetId} (meaning {@code sourceId} imports {@code targetId}).
 * Multiple {@code DependencyEdge} records may share the same {@link EdgeKey}.
 */
public record DependencyEdge(
        String sourceId,
        String targetId,
        String originalSpecifier,
        DependencyKind kind,
        boolean typeOnly,
        int sourceLine,
        int sourceColumn
) {
    public DependencyEdge {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank");
        }
        if (targetId == null || targetId.isBlank()) {
            throw new IllegalArgumentException("targetId must not be blank");
        }
        originalSpecifier = originalSpecifier == null ? "" : originalSpecifier;
        kind = Objects.requireNonNull(kind, "kind must not be null");
        if (sourceLine < 0 || sourceColumn < 0) {
            throw new IllegalArgumentException("sourceLine and sourceColumn must be non-negative");
        }
    }

    public EdgeKey key() {
        return new EdgeKey(sourceId, targetId);
    }
}
