package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyGraph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Iterative Kahn's Algorithm for topological ordering in {@code DEPENDENCY_FIRST} order.
 *
 * <p>Because edge {@code A -> B} means {@code A} depends on {@code B}, leaf modules
 * with {@code outDegree == 0} have no remaining internal dependencies and are emitted first.
 * When a leaf {@code u} is emitted, every dependent {@code p} in {@code reverseAdj(u)}
 * has its remaining dependency count decremented.</p>
 *
 * <p>Complexity: O(V + E) time, O(V) space.</p>
 */
public final class TopologicalSorter {

    private TopologicalSorter() {
    }

    public static TopologicalOrderResult sort(DependencyGraph graph) {
        Objects.requireNonNull(graph, "graph must not be null");

        if (graph.isEmpty()) {
            return TopologicalOrderResult.success(List.of());
        }

        Map<String, Integer> remainingDeps = new HashMap<>(graph.nodeCount());
        Deque<String> ready = new ArrayDeque<>();

        for (String nodeId : graph.nodeIds()) {
            int outDegree = graph.getOutDegree(nodeId);
            remainingDeps.put(nodeId, outDegree);
            if (outDegree == 0) {
                ready.addLast(nodeId);
            }
        }

        List<String> ordered = new ArrayList<>(graph.nodeCount());
        while (!ready.isEmpty()) {
            String current = ready.removeFirst();
            ordered.add(current);
            for (String dependent : graph.getDependents(current)) {
                int updated = remainingDeps.get(dependent) - 1;
                remainingDeps.put(dependent, updated);
                if (updated == 0) {
                    ready.addLast(dependent);
                }
            }
        }

        if (ordered.size() < graph.nodeCount()) {
            List<String> blocked = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : remainingDeps.entrySet()) {
                if (entry.getValue() > 0) {
                    blocked.add(entry.getKey());
                }
            }
            Collections.sort(blocked);
            SccResult scc = TarjanSccFinder.findStronglyConnectedComponents(graph);
            long cyclicCount = scc.cyclicComponents().size();
            int filesInCycles = scc.filesInCyclesCount();
            String reason = String.format(
                    "Graph contains %d cyclic strongly connected component(s) involving %d file(s). "
                            + "A complete topological ordering requires an acyclic graph.",
                    cyclicCount, filesInCycles
            );
            return TopologicalOrderResult.unavailable(blocked, reason);
        }

        return TopologicalOrderResult.success(ordered);
    }
}
