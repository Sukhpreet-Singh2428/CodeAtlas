package com.codeatlas.core.algorithm;

import java.util.List;

/**
 * Result of topological sorting via {@link TopologicalSorter}.
 * When cycles exist, {@code available} is {@code false} and {@code orderedNodeIds} is empty
 * rather than returning a misleading partial ordering.
 */
public record TopologicalOrderResult(
        boolean available,
        boolean acyclic,
        String orderDirection,
        List<String> orderedNodeIds,
        List<String> blockedNodeIds,
        String reason
) {
    public static final String DEPENDENCY_FIRST = "DEPENDENCY_FIRST";

    public TopologicalOrderResult {
        orderedNodeIds = List.copyOf(orderedNodeIds);
        blockedNodeIds = List.copyOf(blockedNodeIds);
    }

    public static TopologicalOrderResult success(List<String> orderedNodeIds) {
        return new TopologicalOrderResult(
                true,
                true,
                DEPENDENCY_FIRST,
                orderedNodeIds,
                List.of(),
                "Graph is acyclic; leaf dependencies appear before their dependents."
        );
    }

    public static TopologicalOrderResult unavailable(List<String> blockedNodeIds, String reason) {
        return new TopologicalOrderResult(
                false,
                false,
                DEPENDENCY_FIRST,
                List.of(),
                blockedNodeIds,
                reason
        );
    }
}
