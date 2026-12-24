package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyGraph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Iterative Breadth-First Search over either forward dependencies or reverse dependents.
 *
 * <p>Complexity: O(V + E) time, O(V) space.</p>
 */
public final class BfsTraversal {

    private BfsTraversal() {
    }

    public static BfsResult traverse(
            DependencyGraph graph,
            String startNodeId,
            TraversalDirection direction
    ) {
        return traverse(graph, startNodeId, direction, null);
    }

    public static BfsResult traverse(
            DependencyGraph graph,
            String startNodeId,
            TraversalDirection direction,
            Integer maxDepth
    ) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(direction, "direction must not be null");
        graph.requireNode(startNodeId);
        if (maxDepth != null && maxDepth < 0) {
            throw new IllegalArgumentException("maxDepth must not be negative");
        }

        List<String> visitOrder = new ArrayList<>();
        Map<String, Integer> distances = new LinkedHashMap<>();
        Map<String, String> parentMap = new LinkedHashMap<>();
        Deque<String> queue = new ArrayDeque<>();

        distances.put(startNodeId, 0);
        queue.addLast(startNodeId);

        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            visitOrder.add(current);
            int currentDistance = distances.get(current);

            if (maxDepth != null && currentDistance >= maxDepth) {
                continue;
            }

            Set<String> neighbors = direction == TraversalDirection.FORWARD
                    ? graph.getDependencies(current)
                    : graph.getDependents(current);

            for (String neighbor : neighbors) {
                if (!distances.containsKey(neighbor)) {
                    distances.put(neighbor, currentDistance + 1);
                    parentMap.put(neighbor, current);
                    queue.addLast(neighbor);
                }
            }
        }

        return new BfsResult(startNodeId, direction, visitOrder, distances, parentMap);
    }

    public static Optional<List<String>> shortestPath(
            DependencyGraph graph,
            String sourceId,
            String targetId,
            TraversalDirection direction
    ) {
        Objects.requireNonNull(graph, "graph must not be null");
        graph.requireNode(sourceId);
        graph.requireNode(targetId);
        return traverse(graph, sourceId, direction).shortestPathTo(targetId);
    }
}
