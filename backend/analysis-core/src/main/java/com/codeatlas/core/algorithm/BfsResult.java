package com.codeatlas.core.algorithm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Result of a breadth-first traversal from {@code startNodeId}.
 */
public record BfsResult(
        String startNodeId,
        TraversalDirection direction,
        List<String> visitOrder,
        Map<String, Integer> distances,
        Map<String, String> parentMap
) {
    public BfsResult {
        visitOrder = List.copyOf(visitOrder);
        distances = Map.copyOf(distances);
        parentMap = Map.copyOf(parentMap);
    }

    /**
     * Reconstructs the shortest traversal path from {@code startNodeId} to {@code targetId},
     * oriented in the direction of traversal.
     */
    public Optional<List<String>> shortestPathTo(String targetId) {
        if (!distances.containsKey(targetId)) {
            return Optional.empty();
        }
        List<String> path = new ArrayList<>();
        String current = targetId;
        while (current != null) {
            path.add(current);
            if (current.equals(startNodeId)) {
                break;
            }
            current = parentMap.get(current);
        }
        Collections.reverse(path);
        return Optional.of(List.copyOf(path));
    }
}
