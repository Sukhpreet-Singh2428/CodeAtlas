package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyGraph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Iterative Depth-First Search preserving deterministic neighbor order and avoiding
 * JVM stack overflow on very deep dependency chains.
 *
 * <p>Complexity: O(V + E) time, O(V) space.</p>
 */
public final class DfsTraversal {

    private DfsTraversal() {
    }

    public static DfsResult traverse(
            DependencyGraph graph,
            String startNodeId,
            TraversalDirection direction
    ) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(direction, "direction must not be null");
        graph.requireNode(startNodeId);

        Set<String> visited = new HashSet<>();
        List<String> visitOrder = new ArrayList<>();
        List<String> postOrder = new ArrayList<>();
        runFrom(graph, startNodeId, direction, visited, visitOrder, postOrder);
        return new DfsResult(visitOrder, postOrder);
    }

    public static DfsResult traverseAll(
            DependencyGraph graph,
            TraversalDirection direction
    ) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(direction, "direction must not be null");

        Set<String> visited = new HashSet<>();
        List<String> visitOrder = new ArrayList<>();
        List<String> postOrder = new ArrayList<>();
        for (String nodeId : graph.nodeIds()) {
            if (!visited.contains(nodeId)) {
                runFrom(graph, nodeId, direction, visited, visitOrder, postOrder);
            }
        }
        return new DfsResult(visitOrder, postOrder);
    }

    private static void runFrom(
            DependencyGraph graph,
            String startNodeId,
            TraversalDirection direction,
            Set<String> visited,
            List<String> visitOrder,
            List<String> postOrder
    ) {
        Deque<Frame> stack = new ArrayDeque<>();
        visited.add(startNodeId);
        visitOrder.add(startNodeId);
        stack.push(new Frame(startNodeId, neighbors(graph, startNodeId, direction).iterator()));

        while (!stack.isEmpty()) {
            Frame frame = stack.peek();
            if (frame.neighbors.hasNext()) {
                String next = frame.neighbors.next();
                if (visited.add(next)) {
                    visitOrder.add(next);
                    stack.push(new Frame(next, neighbors(graph, next, direction).iterator()));
                }
            } else {
                stack.pop();
                postOrder.add(frame.nodeId);
            }
        }
    }

    private static Set<String> neighbors(DependencyGraph graph, String nodeId, TraversalDirection direction) {
        return direction == TraversalDirection.FORWARD
                ? graph.getDependencies(nodeId)
                : graph.getDependents(nodeId);
    }

    private record Frame(String nodeId, Iterator<String> neighbors) {
    }
}
